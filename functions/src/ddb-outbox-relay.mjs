import { GetSecretValueCommand, SecretsManagerClient } from "@aws-sdk/client-secrets-manager";
import { GetParameterCommand, SSMClient } from "@aws-sdk/client-ssm";
import { Kafka } from "kafkajs";

const AUDIT_TOPIC = "audit.records";
const DOMAIN_TOPIC = "smart-kyc-onboarding.events";
const TOPIC_BY_EVENT = new Map([
  ["AuditRecord", AUDIT_TOPIC],
  ["KycDocumentAccessed", AUDIT_TOPIC],
  ["KycFileReady", DOMAIN_TOPIC],
  ["BondCertified", DOMAIN_TOPIC],
  ["BondRejected", DOMAIN_TOPIC],
]);

function requiredEnv(env, key) {
  const value = env[key];
  if (!value || !value.trim()) throw new Error(`Missing required configuration: ${key}`);
  return value;
}

function attributeValue(value) {
  if (value == null || typeof value !== "object") return value;
  if ("S" in value) return value.S;
  if ("N" in value) return Number(value.N);
  if ("BOOL" in value) return value.BOOL;
  if ("NULL" in value) return null;
  if ("M" in value) {
    return Object.fromEntries(
      Object.entries(value.M).map(([key, item]) => [key, attributeValue(item)]),
    );
  }
  if ("L" in value) return value.L.map(attributeValue);
  if ("SS" in value) return value.SS;
  if ("NS" in value) return value.NS.map(Number);
  if ("BS" in value) return value.BS;
  return value;
}

function parseCloudEvent(value) {
  let parsed = value;
  if (typeof value === "string") {
    try {
      parsed = JSON.parse(value);
    } catch {
      throw new Error("Outbox CloudEvent JSON is malformed");
    }
  } else if (value && typeof value === "object" && ("M" in value || "S" in value)) {
    parsed = attributeValue(value);
    if (typeof parsed === "string") {
      try {
        parsed = JSON.parse(parsed);
      } catch {
        throw new Error("Outbox CloudEvent JSON is malformed");
      }
    }
  }
  if (
    !parsed ||
    typeof parsed !== "object" ||
    typeof parsed.type !== "string" ||
    !parsed.data ||
    typeof parsed.data !== "object"
  ) {
    throw new Error("Outbox item is missing a structured CloudEvent");
  }
  return parsed;
}

function eventName(cloudEvent) {
  const parts = cloudEvent.type.split(".");
  return /^v\d+$/.test(parts.at(-1)) ? parts.at(-2) : parts.at(-1);
}

function topicAndKey(cloudEvent) {
  const topic = TOPIC_BY_EVENT.get(eventName(cloudEvent));
  if (!topic) return null;
  const key =
    cloudEvent.subject ??
    (topic === AUDIT_TOPIC
      ? cloudEvent.data.entityId
      : eventName(cloudEvent) === "KycFileReady"
        ? cloudEvent.data.kycFileId
        : cloudEvent.data.memberId);
  if (typeof key !== "string" || !key) throw new Error("Routable CloudEvent has no partition key");
  return { topic, key };
}

function cloudEventFromRecord(record) {
  if (record.eventName !== "INSERT") return null;
  const image = record.dynamodb?.NewImage;
  if (image?.entity?.S !== "Outbox") return null;
  return parseCloudEvent(image.cloudEvent);
}

export function createDdbOutboxHandler({ producer, logger = console }) {
  return async (input) => {
    const records = input?.Records ?? [];
    let firstFailure = -1;
    for (let index = 0; index < records.length; index += 1) {
      const record = records[index];
      try {
        const cloudEvent = cloudEventFromRecord(record);
        if (!cloudEvent) continue;
        const route = topicAndKey(cloudEvent);
        if (!route) continue;
        await producer.send({
          topic: route.topic,
          messages: [
            {
              key: route.key,
              value: JSON.stringify(cloudEvent),
              headers: { "content-type": "application/cloudevents+json" },
            },
          ],
        });
      } catch (error) {
        firstFailure = index;
        logger.error("DynamoDB outbox relay failed", {
          sequenceNumber: record.dynamodb?.SequenceNumber,
          errorType: error?.name ?? "Error",
        });
        break;
      }
    }

    if (firstFailure < 0) return { batchItemFailures: [] };
    return {
      batchItemFailures: records
        .slice(firstFailure)
        .map((record) => ({
          itemIdentifier: record.dynamodb?.SequenceNumber,
        }))
        .filter((failure) => failure.itemIdentifier),
    };
  };
}

async function loadSecret(secrets, secretId) {
  const response = await secrets.send(new GetSecretValueCommand({ SecretId: secretId }));
  const value = response.SecretString;
  if (!value) throw new Error("Kafka password secret is empty");
  try {
    const parsed = JSON.parse(value);
    if (typeof parsed.password === "string") return parsed.password;
  } catch {
    // Messaging module stores Kafka SCRAM passwords as plain SecretString values.
  }
  return value;
}

async function loadCa(ssm, parameterName) {
  const result = await ssm.send(
    new GetParameterCommand({
      Name: parameterName,
      WithDecryption: true,
    }),
  );
  const ca = result.Parameter?.Value;
  if (!ca) throw new Error("Kafka CA parameter is empty");
  return ca;
}

export function createKafkaProducer({ env = process.env, secrets, ssm, KafkaClient = Kafka }) {
  return {
    async connect() {
      const secretId = requiredEnv(env, "KAFKA_PASSWORD_SECRET_ARN");
      const username = requiredEnv(env, "KAFKA_USERNAME");
      const brokers = [requiredEnv(env, "KAFKA_BROKER_ENDPOINT")];
      const caParameter = requiredEnv(env, "BROKER_CA_PARAMETER_NAME");
      const [password, ca] = await Promise.all([
        loadSecret(secrets, secretId),
        loadCa(ssm, caParameter),
      ]);
      const kafka = new KafkaClient({
        clientId: "smart-kyc-onboarding-outbox-relay",
        brokers,
        ssl: { ca: [ca] },
        sasl: { mechanism: "scram-sha-512", username, password },
        retry: { retries: 5 },
      });
      this.client = kafka.producer({ idempotent: true, maxInFlightRequests: 1 });
      await this.client.connect();
    },
    async send(payload) {
      if (!this.client) throw new Error("Kafka producer is not connected");
      return this.client.send(payload);
    },
    async disconnect() {
      if (this.client) await this.client.disconnect();
    },
  };
}

const secrets = new SecretsManagerClient({});
const ssm = new SSMClient({});
const producer = createKafkaProducer({ secrets, ssm });
const handler = createDdbOutboxHandler({ producer });

export async function lambdaHandler(event) {
  await producer.connect();
  try {
    return await handler(event);
  } finally {
    await producer.disconnect();
  }
}
