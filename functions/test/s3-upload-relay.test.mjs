import assert from "node:assert/strict";
import { EventEmitter } from "node:events";
import test from "node:test";
import { createS3UploadHandler } from "../src/s3-upload-relay.mjs";

const bucket = "solidaria-qa-a1-kyc-documents-123456789012";
const fileId = "018f8f2f-1234-7abc-9abc-123456789012";
const documentId = "018f8f2f-5678-7abc-9abc-123456789012";
const eventTime = "2026-12-11T12:34:56.000Z";
const env = {
  KYC_DOCUMENTS_BUCKET: bucket,
  DYNAMODB_TABLE_NAME: "smart-kyc-onboarding",
  RABBITMQ_CREDENTIALS_SECRET_ARN: "arn:aws:secretsmanager:us-west-2:123456789012:secret:relay",
  RABBITMQ_USERNAME: "admin",
  RABBITMQ_URL: "amqps://broker.internal:5671/solidaria",
  BROKER_CA_PARAMETER_NAME: "/solidaria/qa/pki/ca-certificate",
};

function s3Record(overrides = {}) {
  return {
    eventSource: "aws:s3",
    eventName: "ObjectCreated:Put",
    eventTime,
    s3: {
      bucket: { name: bucket },
      object: {
        key: `files%2F${fileId}%2F${documentId}`,
        versionId: "version-1",
        sequencer: "0065F123",
      },
    },
    ...overrides,
  };
}

function dependencies({
  secretString = '{"username":"relay","password":"secret"}',
  documentType = "PORTRAIT",
} = {}) {
  const calls = { db: [], secret: [], ssm: [], connect: [], published: [] };
  const dynamodb = {
    async send(command) {
      calls.db.push(command.input);
      return { Item: { entity: { S: "Document" }, docType: { S: documentType } } };
    },
  };
  const secrets = {
    async send(command) {
      calls.secret.push(command.input);
      return { SecretString: secretString };
    },
  };
  const ssm = {
    async send(command) {
      calls.ssm.push(command.input);
      return { Parameter: { Value: "test-ca" } };
    },
  };
  const channel = new EventEmitter();
  channel.assertExchange = async (...args) => {
    calls.exchange = args;
  };
  channel.publish = (exchange, routingKey, body, options, callback) => {
    calls.published.push({ exchange, routingKey, body: JSON.parse(body), options });
    callback();
    return true;
  };
  channel.waitForConfirms = async () => {};
  channel.close = async () => {};
  const connection = { createConfirmChannel: async () => channel, close: async () => {} };
  const rabbitmq = {
    async connect(url, options) {
      calls.connect.push({ url, options });
      return connection;
    },
  };
  return {
    calls,
    handler: createS3UploadHandler({ dynamodb, secrets, ssm, rabbitmq, env }),
  };
}

test("publishes the contract CloudEvent to the canonical RabbitMQ route without PII", async () => {
  const { calls, handler } = dependencies();
  await handler({ Records: [s3Record()] });

  assert.equal(calls.published.length, 1);
  const [{ exchange, routingKey, body, options }] = calls.published;
  assert.equal(exchange, "solidaria.jobs");
  assert.equal(routingKey, "smart-kyc-onboarding.processing");
  assert.equal(options.contentType, "application/cloudevents+json");
  assert.equal(body.specversion, "1.0");
  assert.equal(body.source, "/services/smart-kyc-onboarding-service");
  assert.equal(body.type, "ec.solidariaplus.membership.KycDocumentUploaded.v1");
  assert.equal(body.dataschema, "urn:solidariaplus:schema:membership:KycDocumentUploaded:v1");
  assert.equal(body.subject, fileId);
  assert.equal(body.correlationid, body.id);
  assert.equal(body.data.documentType, "PORTRAIT");
  assert.equal(body.data.objectKey, `files/${fileId}/${documentId}`);
  assert.equal(body.data.uploadedAt, eventTime);
  assert.deepEqual(Object.keys(body.data).sort(), [
    "documentId",
    "documentType",
    "jobId",
    "kycFileId",
    "objectKey",
    "uploadedAt",
  ]);
  assert.equal(calls.db[0].Key.PK.S, `FILE#${fileId}`);
  assert.equal(calls.db[0].Key.SK.S, `DOC#${documentId}`);
  assert.equal(calls.db[0].ConsistentRead, true);
  assert.equal(calls.connect[0].url, "amqps://relay:secret@broker.internal:5671/solidaria");
  assert.equal(calls.connect[0].options.ca, "test-ca");
});

test("generates stable UUIDv7 job IDs for retried S3 notifications", async () => {
  const first = dependencies();
  const second = dependencies();
  await first.handler({ Records: [s3Record()] });
  await second.handler({ Records: [s3Record()] });
  assert.equal(first.calls.published[0].body.id, second.calls.published[0].body.id);
  assert.match(
    first.calls.published[0].body.id,
    /^[0-9a-f]{8}-[0-9a-f]{4}-7[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/,
  );
});

test("rejects malformed or out-of-scope S3 events before connecting", async () => {
  for (const record of [
    s3Record({ eventName: "ObjectRemoved:Delete" }),
    s3Record({
      s3: { bucket: { name: "other-bucket" }, object: { key: `files/${fileId}/${documentId}` } },
    }),
    s3Record({ s3: { bucket: { name: bucket }, object: { key: "files/not-an-id/not-an-id" } } }),
    s3Record({
      s3: { bucket: { name: bucket }, object: { key: `files/${fileId}/${documentId}` } },
    }),
  ]) {
    const { calls, handler } = dependencies();
    await assert.rejects(handler({ Records: [record] }));
    assert.equal(calls.connect.length, 0);
  }
});

test("rejects a document type not present in the D-01 document item", async () => {
  const { calls, handler } = dependencies({ documentType: "UNKNOWN" });
  await assert.rejects(handler({ Records: [s3Record()] }), /does not match a stored KYC document/);
  assert.equal(calls.published.length, 0);
});

test("fails configuration, missing document and secret retrieval errors for async retry/DLQ handling", async () => {
  const invalidConfig = createS3UploadHandler({
    dynamodb: { send: async () => ({}) },
    secrets: { send: async () => ({ SecretString: "{}" }) },
    ssm: { send: async () => ({ Parameter: { Value: "ca" } }) },
    rabbitmq: {
      connect: async () => {
        throw new Error("should not connect");
      },
    },
    env: { ...env, RABBITMQ_CREDENTIALS_SECRET_ARN: "" },
  });
  await assert.rejects(invalidConfig({ Records: [s3Record()] }), /Missing required configuration/);

  const invalidSecret = createS3UploadHandler({
    dynamodb: {
      send: async () => ({ Item: { entity: { S: "Document" }, docType: { S: "PORTRAIT" } } }),
    },
    secrets: { send: async () => ({ SecretString: "{}" }) },
    ssm: { send: async () => ({ Parameter: { Value: "ca" } }) },
    rabbitmq: {
      connect: async () => {
        throw new Error("should not connect");
      },
    },
    env,
  });
  await assert.rejects(
    invalidSecret({ Records: [s3Record()] }),
    /must contain username and password/,
  );

  const unavailableSecret = createS3UploadHandler({
    dynamodb: {
      send: async () => ({ Item: { entity: { S: "Document" }, docType: { S: "PORTRAIT" } } }),
    },
    secrets: {
      send: async () => {
        throw new Error("secret store unavailable");
      },
    },
    ssm: { send: async () => ({ Parameter: { Value: "ca" } }) },
    rabbitmq: {
      connect: async () => {
        throw new Error("should not connect");
      },
    },
    env,
  });
  await assert.rejects(unavailableSecret({ Records: [s3Record()] }), /secret store unavailable/);

  const missingDoc = createS3UploadHandler({
    dynamodb: { send: async () => ({}) },
    secrets: { send: async () => ({ SecretString: '{"username":"relay","password":"secret"}' }) },
    ssm: { send: async () => ({ Parameter: { Value: "ca" } }) },
    rabbitmq: {
      connect: async () => {
        throw new Error("should not connect");
      },
    },
    env,
  });
  await assert.rejects(
    missingDoc({ Records: [s3Record()] }),
    /does not match a stored KYC document/,
  );
});

test("rejects unroutable publishes", async () => {
  const failingChannel = new EventEmitter();
  failingChannel.assertExchange = async () => {};
  failingChannel.publish = (exchange, routingKey, body, options, callback) => {
    failingChannel.emit("return", { properties: options });
    callback();
  };
  failingChannel.waitForConfirms = async () => {};
  failingChannel.close = async () => {};
  const failingHandler = createS3UploadHandler({
    dynamodb: {
      send: async () => ({ Item: { entity: { S: "Document" }, docType: { S: "PORTRAIT" } } }),
    },
    secrets: { send: async () => ({ SecretString: '{"username":"relay","password":"secret"}' }) },
    ssm: { send: async () => ({ Parameter: { Value: "ca" } }) },
    rabbitmq: {
      connect: async () => ({
        createConfirmChannel: async () => failingChannel,
        close: async () => {},
      }),
    },
    env,
  });
  await assert.rejects(failingHandler({ Records: [s3Record()] }), /did not route/);
});
