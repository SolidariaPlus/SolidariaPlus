# Load tests (ADR-103)

The scripts run `constant-arrival-rate` (150 req/s for 667 s is about 100 000 requests). Thresholds: errors
under 1 %, p95 per endpoint. Tokens come from a member sign-in done by each VU and renewed before the 10-minute
expiry, so password hashing is not part of the load.

| Script                               | Slot | Checks                                                     | Variables                                                                                                 |
| ------------------------------------ | ---- | ---------------------------------------------------------- | --------------------------------------------------------------------------------------------------------- |
| `identity-access.js`                 | A1   | Discovery, JWKS and 401 without token, p95 200 ms          | `BASE_URL`, `ORIGIN_VERIFY`                                                                               |
| `member-eligibility.js`              | A1   | Eligibility query of MS-01, p95 100 ms (RNF-01-01)         | `BASE_URL`, `ORIGIN_VERIFY`, `MEMBER_NUMBER`, `MEMBER_PASSWORD`, `MEMBER_ID` (or `TOKEN`)                 |
| `core-savings-statement.js`          | A2   | `accountStatement` of MS-03 with RN-02-15, p95 300 ms      | `BASE_URL`, `ORIGIN_VERIFY`, `AUTH_ORIGIN`, `MEMBER_NUMBER`, `MEMBER_PASSWORD`, `ACCOUNT_ID` (or `TOKEN`) |
| `core-savings-grpc.js`               | A2   | `CreditAccount` and `DebitAccount`, p95 150 ms (RNF-03-01) | `GRPC_ADDR`, `ACCOUNT_ID`, `AUTH_ORIGIN`, `M2M_CLIENT_ID`, `M2M_CLIENT_SECRET`, member credentials        |
| `interest-and-contributions-dues.js` | A2   | `myDues` of MS-04, p95 200 ms (RF-04-11)                   | `BASE_URL`, `ORIGIN_VERIFY`, `AUTH_ORIGIN`, `MEMBER_NUMBER`, `MEMBER_PASSWORD` (or `TOKEN`)               |

Optional: `RATE`, `DURATION`, `VUS`, `MAX_VUS`, `P95_MS`, `CLIENT_ID`, `REDIRECT_URI`, `PROFILE` (`L1` 150 req/s,
`L2` 750 req/s, MS-03 only). A quick check: `RATE=5 DURATION=1m`.

MS-03 runs in account A2, while the sign-in (MS-17) is in A1: `AUTH_ORIGIN` is the public origin of A1. The gRPC
calls carry two tokens (ADR-116): the service token (`SERVICE_TOKEN`, or client credentials of
`M2M_CLIENT_ID`/`M2M_CLIENT_SECRET` with scope `savings.command`) in `authorization`, and the member token (`TOKEN`,
or the sign-in) in `x-user-token`. The gRPC port is not behind the HTTP API, so `GRPC_ADDR` is a private address
reachable from the runner.

`ci.yml` compiles both scripts (`k6 inspect`), and `deploy-qa.yml` runs a short pass of `identity-access.js`
(20 req/s for 60 s) after each smoke test. `promote-prod.yml` runs one of 10 req/s for 60 s after promoting
MS-17; `member-eligibility.js` never runs in Production.

For MS-01, `ci.yml` also runs `member-eligibility.js` against a local stack
(`services/d01-membership/member-management-service/postman/run.sh load`), and `deploy-qa.yml` runs a
short pass (20 req/s for 60 s) after deploying it, when the load member below is configured.

For MS-03, `load-ms03` of `ci.yml` uses a local stack on a GitHub runner, not QA. `deploy-qa.yml` runs a short
pass of `core-savings-statement.js` (20 req/s for 60 s) against QA-A2 when `LOAD_MEMBER_NUMBER`,
`LOAD_MEMBER_PASSWORD` and `LOAD_ACCOUNT_ID` are set.

The `LoadTest` workflow runs the full load in QA only, from the runner of the account. It needs the secrets
`LOAD_MEMBER_NUMBER` and `LOAD_MEMBER_PASSWORD` and the variable `LOAD_MEMBER_ID` in the `qa` environment: an
activated member of QA.

For MS-04, `load-ms04` of `ci.yml` runs `services/d02-savings/interest-and-contributions-service/postman/run.sh load`
on a GitHub runner (gRPC p95 200 ms and the accrual of 10,000 accounts in 10 minutes), and `deploy-qa.yml` runs a short
pass of `interest-and-contributions-dues.js` when `LOAD_MEMBER_NUMBER` and `LOAD_MEMBER_PASSWORD` are set.
