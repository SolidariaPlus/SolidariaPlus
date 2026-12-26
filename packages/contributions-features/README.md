# @solidariaplus/contributions-features

Web screens of MS-04 interest-and-contributions-service, over its GraphQL API.

| Actor      | Screen                                   | Operation                                       |
| ---------- | ---------------------------------------- | ----------------------------------------------- |
| Member     | Home summary, `/dues`                    | `myDues`                                        |
| Teller     | `/dues/lookup`, member page, member dues | `dues(memberId)`                                |
| Board      | Same as the teller                       | `dues(memberId)`                                |
| Board      | `/interest-rates`                        | `interestRates(productCode)`, `setInterestRate` |
| Board      | `/dues/extraordinary`                    | `issueExtraordinaryDue`                         |
| Accountant | `/interest-rates` (read only)            | `interestRates(productCode)`                    |
| Accountant | `/interest-reconciliation`               | `interestReconciliation(periodMonth)`           |
