# Changelog

All notable changes to identity-access-service are documented here by release-please.

## Unreleased

### Testing

- The pipeline shows one job per kind of test: static analysis, architecture, unit, integration, coverage
  gate (80 %) and functional, each with its report and a summary.
- Unit tests run without containers; the Testcontainers tests carry the tag `integration`.
- The Postman collection runs unattended (`postman/run.sh`), locally and in CI from `qa` onwards.
- Load: a short k6 pass also runs after promoting to Production, over the public read endpoints.
- README: how to run each kind of test; the key rotation check uses the HTTP API URL instead of CloudFront.

### Bug Fixes

- The mobile sign-in returns to the app (KAN-77): the redirect to `ec.solidariaplus.mobile:/oauth2/callback`
  no longer gets the `/auth` context path in front, which left the member in the web client.

### Features

- Hexagonal service base (KAN-2 §5.7): domain, application ports and adapters for OAuth 2.1, pages,
  REST, Kafka consumers, persistence, directory, cache, outbox messaging and field encryption.
- Spring Authorization Server with ES256 tokens, PKCE public clients with rotating refresh tokens and
  reuse detection, TOTP second factor for staff, activation codes and authenticator resets.
- Profiles `local`, `qa` and `prod` with every secret from AWS Secrets Manager (LocalStack locally).
- Flyway migration `V1__init.sql`, Actuator probes, Prometheus metrics, ECS JSON logs and Sentry.
- Persistence of the identity model (KAN-39): `V1__init.sql` with `oauth2_registered_client`, a `COMMENT`
  on every column and a check on the authenticator reset columns; JDBC registered clients synchronised
  from `application.yml`; synthetic seed `R__synthetic_seed.sql` for the `local` and `qa` profiles.
- Valkey keys under `ia:`: per-address sign-in rate limit (`ia:rl`, 429 with `Retry-After`) and revoked
  sessions (`ia:revoked`) checked by the REST API; counters set their TTL atomically.
- Testcontainers integration tests against PostgreSQL and Valkey.
