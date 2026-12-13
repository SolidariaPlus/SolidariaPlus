import { DynamoDBClient, GetItemCommand } from "@aws-sdk/client-dynamodb";
import { GetSecretValueCommand, SecretsManagerClient } from "@aws-sdk/client-secrets-manager";
import { GetParameterCommand, SSMClient } from "@aws-sdk/client-ssm";
import amqp from "amqplib";
import { CONTENT_TYPE, KYC_DOCUMENT_TYPES, isUuidV7, uuidV7From } from "./cloud-events.mjs";

const EXCHANGE = "solidaria.jobs";
const ROUTING_KEY = "smart-kyc-onboarding.processing";
const EVENT_TYPE = "ec.solidariaplus.membership.KycDocumentUploaded.v1";
const DATA_SCHEMA = "urn:solidariaplus:schema:membership:KycDocumentUploaded:v1";
const SOURCE = "/services/smart-kyc-onboarding-service";

function requiredEnv(env, key) {
  const value = env[key];
  if (!value || !value.trim()) throw new Error(`Missing required configuration: ${key}`);
  return value;
}

function decodeS3Key(key) {
  if (typeof key !== "string") throw new Error("S3 event object key is missing");
  return decodeURIComponent(key.replace(/\+/g, " "));
}

function parseS3Record(record, bucketName) {
  if (
    record?.eventSource !== "aws:s3" ||
    !record.eventName?.startsWith("ObjectCreated:") ||
    record.s3?.bucket?.name !== bucketName
  ) {
    throw new Error("Unsupported S3 event record");
  }

  const key = decodeS3Key(record.s3.object?.key);
  const match = /^files\/([0-9a-f-]{36})\/([0-9a-f-]{36})$/i.exec(key);
  if (!match || !isUuidV7(match[1]) || !isUuidV7(match[2])) {
    throw new Error("S3 object key does not identify a KYC document");
  }
  const uploadedAt = record.eventTime;
  if (!uploadedAt || !Number.isFinite(Date.parse(uploadedAt))) {
    throw new Error("S3 event timestamp is invalid");
  }
  const versionId = record.s3.object.versionId;
  const sequencer = record.s3.object.sequencer;
  if (!versionId && !sequencer) throw new Error("S3 event has no stable object version");

  return {
    key,
    fileId: match[1].toLowerCase(),
    documentId: match[2].toLowerCase(),
    uploadedAt: new Date(uploadedAt).toISOString(),
    eventId: uuidV7From(
      uploadedAt,
      JSON.stringify([record.s3.bucket.name, key, versionId ?? "", sequencer ?? ""]),
    ),
  };
}

async function loadSecret(client, secretId, username) {
  const result = await client.send(new GetSecretValueCommand({ SecretId: secretId }));
  if (!result.SecretString) throw new Error("RabbitMQ secret has no SecretString");
  let parsed;
  try {
    parsed = JSON.parse(result.SecretString);
  } catch {
    // The existing broker secret stores only a generated administrator password.
  }
  if (parsed !== undefined) {
    const credentials = parsed;
    if (
      typeof credentials.username === "string" &&
      credentials.username &&
      typeof credentials.password === "string" &&
      credentials.password
    ) {
      return credentials;
    }
    if (credentials && typeof credentials === "object") {
      throw new Error("RabbitMQ JSON secret must contain username and password");
    }
  }
  if (!username || typeof result.SecretString !== "string") {
    throw new Error("RabbitMQ secret must contain username and password");
  }
  return { username, password: result.SecretString };
}

function uploadEvent({ eventId, fileId, documentId, documentType, objectKey, uploadedAt }) {
  return {
    specversion: "1.0",
    id: eventId,
    source: SOURCE,
    type: EVENT_TYPE,
    subject: fileId,
    time: uploadedAt,
    datacontenttype: "application/json",
    dataschema: DATA_SCHEMA,
    correlationid: eventId,
    data: {
      jobId: eventId,
      kycFileId: fileId,
      documentId,
      documentType,
      objectKey,
      uploadedAt,
    },
  };
}

async function readCa(ssmClient, parameterName) {
  const response = await ssmClient.send(
    new GetParameterCommand({
      Name: parameterName,
      WithDecryption: true,
    }),
  );
  const ca = response.Parameter?.Value;
  if (!ca) throw new Error("RabbitMQ CA parameter is empty");
  return ca;
}

async function publishConfirm(channel, event) {
  const body = Buffer.from(JSON.stringify(event));
  let returned = false;
  const onReturn = (message) => {
    if (message.properties.messageId === event.id) returned = true;
  };
  channel.on("return", onReturn);
  try {
    await new Promise((resolve, reject) => {
      channel.publish(
        EXCHANGE,
        ROUTING_KEY,
        body,
        {
          contentType: CONTENT_TYPE,
          messageId: event.id,
          correlationId: event.correlationid,
          persistent: true,
          mandatory: true,
        },
        (error) => (error ? reject(error) : resolve()),
      );
    });
    if (returned) throw new Error("RabbitMQ did not route the KYC upload job");
  } finally {
    channel.off("return", onReturn);
  }
}

export function createS3UploadHandler({
  dynamodb,
  secrets,
  ssm,
  rabbitmq = amqp,
  env = process.env,
}) {
  return async (input) => {
    const bucket = requiredEnv(env, "KYC_DOCUMENTS_BUCKET");
    const tableName = requiredEnv(env, "DYNAMODB_TABLE_NAME");
    const secretId = requiredEnv(env, "RABBITMQ_CREDENTIALS_SECRET_ARN");
    const brokerUrl = new URL(requiredEnv(env, "RABBITMQ_URL"));
    const caParameter = requiredEnv(env, "BROKER_CA_PARAMETER_NAME");
    const records = input?.Records;
    if (!Array.isArray(records) || records.length === 0) {
      throw new Error("S3 event must contain at least one record");
    }

    const parsed = records.map((record) => parseS3Record(record, bucket));
    const jobs = [];
    for (const record of parsed) {
      const result = await dynamodb.send(
        new GetItemCommand({
          TableName: tableName,
          Key: {
            PK: { S: `FILE#${record.fileId}` },
            SK: { S: `DOC#${record.documentId}` },
          },
          ProjectionExpression: "entity, docType",
          ConsistentRead: true,
        }),
      );
      const item = result.Item;
      if (item?.entity?.S !== "Document" || !KYC_DOCUMENT_TYPES.has(item.docType?.S)) {
        throw new Error("S3 upload does not match a stored KYC document");
      }
      jobs.push(
        uploadEvent({
          ...record,
          documentType: item.docType.S,
          objectKey: record.key,
        }),
      );
    }

    const credentials = await loadSecret(secrets, secretId, requiredEnv(env, "RABBITMQ_USERNAME"));
    const ca = await readCa(ssm, caParameter);
    brokerUrl.username = credentials.username;
    brokerUrl.password = credentials.password;

    const channelConnection = await rabbitmq.connect(brokerUrl.toString(), { ca });
    try {
      const channel = await channelConnection.createConfirmChannel();
      try {
        await channel.assertExchange(EXCHANGE, "direct", { durable: true });
        for (const job of jobs) await publishConfirm(channel, job);
        await channel.waitForConfirms();
      } finally {
        await channel.close();
      }
    } finally {
      await channelConnection.close();
    }
  };
}

const dynamodb = new DynamoDBClient({});
const secrets = new SecretsManagerClient({});
const ssm = new SSMClient({});
export const handler = createS3UploadHandler({ dynamodb, secrets, ssm });
