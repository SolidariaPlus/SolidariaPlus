# Load tests (ADR-103)

`identity-access.js` runs 150 req/s for 667 s (about 100 000 requests) with `constant-arrival-rate`.
Thresholds: errors under 1 %, p95 under 200 ms per endpoint (discovery, JWKS, 401 without token).
Sign-in is not in the load, so password hashing is not measured.

| Script               | Checks                                            | Variables                  |
| -------------------- | ------------------------------------------------- | -------------------------- |
| `identity-access.js` | Discovery, JWKS and 401 without token, p95 200 ms | `BASE_URL`, `ORIGIN_VERIFY` |

Optional: `RATE`, `DURATION`, `VUS`, `MAX_VUS`, `P95_MS`. A quick check: `RATE=5 DURATION=1m`.

- `deploy-qa` runs a short pass (see its `load` job) after the smoke test.
- `promote-prod` runs one of 10 req/s for 60 s after promoting MS-17 (public read endpoints only).
- The `LoadTest` workflow runs the full load by hand, in QA only, from the runner of the account.
