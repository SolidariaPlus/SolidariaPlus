import assert from "node:assert/strict";
import test from "node:test";
import { createDdbOutboxHandler, createKafkaProducer } from "../src/ddb-outbox-relay.mjs";

function outboxRecord(type, data, overrides = {}) {
  return {
    eventName: "INSERT",
    dynamodb: {
      SequenceNumber: `${type}-sequence`,
      NewImage: {
        entity: { S: "Outbox" },
        cloudEvent: {
          S: JSON.stringify({
            specversion: "1.0",
            id: "018f8f2f-1234-7abc-9abc-123456789012",
            source: "/d01/smart-kyc-onboarding",
            type,
            data,
          }),
        },
      },
    },
    ...overrides,
  };
}

test("routes audit access, KYC ready and bond events while preserving the envelope", async () => {
  const sent = [];
  const handler = createDdbOutboxHandler({
    producer: { send: async (message) => sent.push(message) },
  });
  const audit = outboxRecord("KycDocumentAccessed", {
    entityId: "FILE#file-1",
    action: "KYC_DOCUMENT_ACCESSED",
  });
  const ready = outboxRecord("ec.solidariaplus.membership.KycFileReady.v1", {
    kycFileId: "file-1",
    memberId: "member-1",
  });
  const certified = outboxRecord("BondCertified", { memberId: "member-2", kycFileId: "file-2" });
  const rejected = outboxRecord("BondRejected", { memberId: "member-3", kycFileId: "file-3" });
  await handler({ Records: [audit, ready, certified, rejected] });

  assert.deepEqual(
    sent.map((item) => item.topic),
    [
      "audit.records",
      "smart-kyc-onboarding.events",
      "smart-kyc-onboarding.events",
      "smart-kyc-onboarding.events",
    ],
  );
  assert.deepEqual(
    sent.map((item) => item.messages[0].key),
    ["FILE#file-1", "file-1", "member-2", "member-3"],
  );
  assert.equal(sent[0].messages[0].value, JSON.stringify(JSON.parse(sent[0].messages[0].value)));
  assert.equal(JSON.parse(sent[0].messages[0].value).id, "018f8f2f-1234-7abc-9abc-123456789012");
  assert.equal(sent[0].messages[0].headers["content-type"], "application/cloudevents+json");
});

test("ignores non-inserts, non-outbox rows and unmapped outbox event types", async () => {
  const sent = [];
  const handler = createDdbOutboxHandler({ producer: { send: async (event) => sent.push(event) } });
  await handler({
    Records: [
      outboxRecord("KycFileReady", {}, { eventName: "MODIFY" }),
      outboxRecord(
        "KycFileReady",
        {},
        {
          dynamodb: { SequenceNumber: "not-outbox", NewImage: { entity: { S: "Document" } } },
        },
      ),
      outboxRecord("KycFileOpened", { kycFileId: "file-1" }),
    ],
  });
  assert.deepEqual(sent, []);
});

test("accepts the DynamoDB map representation and an explicit CloudEvent subject", async () => {
  const sent = [];
  const cloudEvent = {
    specversion: "1.0",
    id: "event-id",
    source: "/service",
    type: "ec.solidariaplus.membership.KycFileReady.v1",
    subject: "subject-key",
    data: { kycFileId: "different-data-key" },
  };
  const handler = createDdbOutboxHandler({ producer: { send: async (event) => sent.push(event) } });
  await handler({
    Records: [
      {
        eventName: "INSERT",
        dynamodb: {
          SequenceNumber: "map-event",
          NewImage: {
            entity: { S: "Outbox" },
            cloudEvent: {
              M: Object.fromEntries(
                Object.entries(cloudEvent).map(([key, value]) => [
                  key,
                  typeof value === "object"
                    ? {
                        M: Object.fromEntries(
                          Object.entries(value).map(([dataKey, dataValue]) => [
                            dataKey,
                            { S: dataValue },
                          ]),
                        ),
                      }
                    : { S: value },
                ]),
              ),
            },
          },
        },
      },
    ],
  });
  assert.equal(sent[0].messages[0].key, "subject-key");
  assert.deepEqual(JSON.parse(sent[0].messages[0].value), cloudEvent);
});

test("returns the failed stream record and all later sequence numbers for ordered retries", async () => {
  const sent = [];
  let count = 0;
  const handler = createDdbOutboxHandler({
    producer: {
      async send(message) {
        sent.push(message);
        count += 1;
        if (count === 2) throw new Error("broker unavailable");
      },
    },
    logger: { error() {} },
  });
  const result = await handler({
    Records: [
      outboxRecord("KycFileReady", { kycFileId: "one" }),
      outboxRecord("BondCertified", { memberId: "two" }),
      outboxRecord("BondRejected", { memberId: "three" }),
    ],
  });
  assert.deepEqual(result.batchItemFailures, [
    { itemIdentifier: "BondCertified-sequence" },
    { itemIdentifier: "BondRejected-sequence" },
  ]);
  assert.equal(sent.length, 2);
});

test("surfaces malformed routable outbox records as poison failures", async () => {
  const handler = createDdbOutboxHandler({
    producer: { send: async () => {} },
    logger: { error() {} },
  });
  const result = await handler({
    Records: [
      {
        eventName: "INSERT",
        dynamodb: {
          SequenceNumber: "poison",
          NewImage: { entity: { S: "Outbox" }, cloudEvent: { S: "{" } },
        },
      },
    ],
  });
  assert.deepEqual(result.batchItemFailures, [{ itemIdentifier: "poison" }]);
});

test("loads Kafka credentials and broker CA, and reports missing config or secret errors", async () => {
  const calls = { secret: [], parameter: [], kafka: [], sent: [] };
  class FakeKafka {
    constructor(options) {
      calls.kafka.push(options);
    }

    producer(options) {
      calls.producerOptions = options;
      return {
        connect: async () => {
          calls.connected = true;
        },
        send: async (message) => calls.sent.push(message),
        disconnect: async () => {
          calls.disconnected = true;
        },
      };
    }
  }
  const env = {
    KAFKA_PASSWORD_SECRET_ARN: "secret-arn",
    KAFKA_USERNAME: "smart-kyc-onboarding-service",
    KAFKA_BROKER_ENDPOINT: "broker.internal:9092",
    BROKER_CA_PARAMETER_NAME: "/solidaria/qa/pki/ca-certificate",
  };
  const producer = createKafkaProducer({
    env,
    KafkaClient: FakeKafka,
    secrets: {
      send: async (command) => {
        calls.secret.push(command.input);
        return { SecretString: "scram-password" };
      },
    },
    ssm: {
      send: async (command) => {
        calls.parameter.push(command.input);
        return { Parameter: { Value: "root-ca" } };
      },
    },
  });
  await producer.connect();
  await producer.send({ topic: "audit.records", messages: [] });
  await producer.disconnect();
  assert.equal(calls.kafka[0].sasl.username, "smart-kyc-onboarding-service");
  assert.equal(calls.kafka[0].sasl.password, "scram-password");
  assert.deepEqual(calls.kafka[0].ssl.ca, ["root-ca"]);
  assert.equal(calls.connected, true);
  assert.equal(calls.disconnected, true);

  const missingConfig = createKafkaProducer({
    env: { ...env, KAFKA_PASSWORD_SECRET_ARN: "" },
    KafkaClient: FakeKafka,
    secrets: { send: async () => ({ SecretString: "password" }) },
    ssm: { send: async () => ({ Parameter: { Value: "ca" } }) },
  });
  await assert.rejects(missingConfig.connect(), /Missing required configuration/);

  const unavailableSecret = createKafkaProducer({
    env,
    KafkaClient: FakeKafka,
    secrets: {
      send: async () => {
        throw new Error("secret store unavailable");
      },
    },
    ssm: { send: async () => ({ Parameter: { Value: "ca" } }) },
  });
  await assert.rejects(unavailableSecret.connect(), /secret store unavailable/);
});
