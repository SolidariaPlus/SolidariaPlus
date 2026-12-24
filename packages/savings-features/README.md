# @solidariaplus/savings-features

Web screens of MS-03 core-savings-service. The browser only reads (GraphQL); movements and holds
are gRPC commands of other services.

| Requirement                   | In the web client                                                  |
| ----------------------------- | ------------------------------------------------------------------ |
| RF-03-01 account on admission | Member page shows the account, or that it is not open yet          |
| RF-03-02 to 05, 11            | No screen: service commands; their movements show in the statement |
| RF-03-06 right to transact    | Warning with the reason on the account                             |
| RF-03-07 holds                | Available, balance and held amounts                                |
| RF-03-08 statement            | Period, opening, running and closing balances, not-insured notice  |
| RF-03-09, 10                  | No screen: system processes (gRPC)                                 |
| RF-03-12 rebuild              | Board only, reports whether the balance matched                    |
| RF-03-13, 14                  | Not implemented (Could)                                            |

N-09 and N-11 are not shown: their approved wording is not in the repository.
