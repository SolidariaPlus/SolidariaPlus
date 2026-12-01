# Load tests (ADR-103)

| Script                  | Checks                                         | Variables                                           |
| ----------------------- | ---------------------------------------------- | --------------------------------------------------- |
| `member-eligibility.js` | Eligibility query of MS-01, p95 100 ms or less | `BASE_URL`, `TOKEN`, `MEMBER_ID`, `VUS`, `DURATION` |

`load-test.yml` does not run them yet: it needs a way to obtain a token in QA without a person.
