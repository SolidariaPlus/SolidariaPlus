# MS-02 Lambda relays

These Node 24 functions are bundled for Terraform and have focused unit tests:

```sh
pnpm --filter @solidariaplus/lambda-relays test
pnpm --filter @solidariaplus/lambda-relays build
```

The S3 relay publishes structured CloudEvents to `solidaria.jobs` with routing key
`smart-kyc-onboarding.processing`. It reads the stored document type from the D-01 row and creates
a stable UUIDv7 job ID from the S3 object version so delivery retries reuse the same event ID.

The DynamoDB Stream relay reads only new `Outbox` rows. Routable event CloudEvents are passed through
without changing their JSON envelope; Kafka keys use `subject`, or the contract's entity key where
the current service serializer omits `subject`. Unrecognized event types are acknowledged without
publishing. Failed batches are retried and poison batches are sent to their configured SQS failure
queue.
