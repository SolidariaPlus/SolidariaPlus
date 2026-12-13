# MS-02 Lambda relays

Build the bundled Node 24 Lambda assets before planning or applying the environment roots:

```sh
pnpm --filter @solidariaplus/lambda-relays build
```

The S3 relay retries asynchronous failures and sends exhausted invocations to its SQS failure
queue. The DynamoDB Stream relay uses partial batch failures, retries records for up to five
attempts, and sends exhausted/poison batches to its SQS failure queue. It preserves the outbox
CloudEvent body and uses the event subject (or the contract's entity key fallback) as the Kafka
partition key.

The S3 relay currently uses the broker's existing administrator password secret because the
RabbitMQ internal user setup has no independently provisioned relay account. IAM limits access to
that single secret, but the RabbitMQ credential itself is broader than the relay's publish need.
