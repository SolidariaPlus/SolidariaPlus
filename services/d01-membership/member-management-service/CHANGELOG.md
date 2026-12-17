# Changelog

All notable changes to member-management-service are documented here by release-please.

## Unreleased

### Testing

- Unit tests of the application use cases; they need no Docker.
- Functional tests with Postman against the running service (`postman/run.sh`), with a local token issuer.
- k6 load test of the eligibility query in CI against a local stack, and after deploying to QA.
