# Load tests (ADR-103)

Both scripts run 150 req/s for 667 s (about 100 000 requests) with `constant-arrival-rate`. Thresholds: errors
under 1 %, p95 per endpoint. Tokens come from a member sign-in done by each VU and renewed before the 10-minute
expiry, so password hashing is not part of the load.

| Script                  | Checks                                             | Variables                                                                                 |
| ----------------------- | -------------------------------------------------- | ----------------------------------------------------------------------------------------- |
| `identity-access.js`    | Discovery, JWKS and 401 without token, p95 200 ms  | `BASE_URL`, `ORIGIN_VERIFY`                                                               |
| `member-eligibility.js` | Eligibility query of MS-01, p95 100 ms (RNF-01-01) | `BASE_URL`, `ORIGIN_VERIFY`, `MEMBER_NUMBER`, `MEMBER_PASSWORD`, `MEMBER_ID` (or `TOKEN`) |

`smart-kyc-onboarding.js` (MS-02, KAN-126) is not part of the QA workflow yet. It takes a TELLER `TOKEN` plus `KYC_FILE_ID` and
`DOCUMENT_ID`, and measures `kycFile` (p95 300 ms) and `documentDownload` (p95 500 ms, one audit write per call, so
`DOWNLOAD_RATE` defaults to 10/s). `WRITE=1` adds `openKycFile` (QA only, it creates files). Local: `BASE_URL=http://localhost:8082 GRAPHQL_PATH=/graphql`.

Optional: `RATE`, `DURATION`, `VUS`, `MAX_VUS`, `P95_MS`, `CLIENT_ID`, `REDIRECT_URI`. A quick check: `RATE=5 DURATION=1m`.

`ci.yml` compiles both scripts (`k6 inspect`), and `deploy-qa.yml` runs a short pass of `identity-access.js`
(20 req/s for 60 s) after each smoke test.

The `LoadTest` workflow runs the full load in QA only, from the runner of the account. It needs the secrets
`LOAD_MEMBER_NUMBER` and `LOAD_MEMBER_PASSWORD` and the variable `LOAD_MEMBER_ID` in the `qa` environment: an
activated member of QA.
