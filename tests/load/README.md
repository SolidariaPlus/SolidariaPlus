# Load tests (ADR-103)

Both scripts run 150 req/s for 667 s (about 100 000 requests) with `constant-arrival-rate`. Thresholds: errors
under 1 %, p95 per endpoint. Tokens come from a member sign-in done by each VU and renewed before the 10-minute
expiry, so password hashing is not part of the load.

| Script                  | Checks                                             | Variables                                                                                 |
| ----------------------- | -------------------------------------------------- | ----------------------------------------------------------------------------------------- |
| `identity-access.js`    | Discovery, JWKS and 401 without token, p95 200 ms  | `BASE_URL`, `ORIGIN_VERIFY`                                                               |
| `member-eligibility.js` | Eligibility query of MS-01, p95 100 ms (RNF-01-01) | `BASE_URL`, `ORIGIN_VERIFY`, `MEMBER_NUMBER`, `MEMBER_PASSWORD`, `MEMBER_ID` (or `TOKEN`) |

Optional: `RATE`, `DURATION`, `VUS`, `MAX_VUS`, `P95_MS`, `CLIENT_ID`, `REDIRECT_URI`. A quick check: `RATE=5 DURATION=1m`.

`ci.yml` compiles both scripts (`k6 inspect`), and `deploy-qa.yml` runs a short pass of `identity-access.js`
(20 req/s for 60 s) after each smoke test. `promote-prod.yml` runs one of 10 req/s for 60 s after promoting
MS-17; `member-eligibility.js` never runs in Production.

For MS-01, `ci.yml` also runs `member-eligibility.js` against a local stack
(`services/d01-membership/member-management-service/postman/run.sh load`), and `deploy-qa.yml` runs a
short pass (20 req/s for 60 s) after deploying it, when the load member below is configured.

The `LoadTest` workflow runs the full load in QA only, from the runner of the account. It needs the secrets
`LOAD_MEMBER_NUMBER` and `LOAD_MEMBER_PASSWORD` and the variable `LOAD_MEMBER_ID` in the `qa` environment: an
activated member of QA.
