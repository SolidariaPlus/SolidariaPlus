# @solidariaplus/teller-features

Screens of the teller window (MS-08) for the web client. `createTellerModule` adds the routes,
navigation entries and home blocks.

| Route          | Role          | Screen                                                                |
| -------------- | ------------- | --------------------------------------------------------------------- |
| `/cash-window` | TELLER        | Till, member by number, deposit, dues collection, withdrawal, receipt |
| `/operations`  | TELLER, BOARD | Operations of the session or of a date; the teller asks for reversals |
| `/receipts`    | TELLER        | Receipt by folio, with its verification                               |
| `/reversals`   | BOARD         | Authorization of reversals and till summaries                         |
| `/withdraw`    | MEMBER        | Withdrawal code of 2 minutes                                          |
| `/my-receipts` | MEMBER        | Own receipts                                                          |

## Rules that the screens keep

- A money operation is written to `localStorage` (`teller.pending:<subject>`) before it is sent.
  While its outcome is unknown, even after closing the tab or the desktop app, the form is replaced
  by a notice and a repeated send uses the same idempotency key. A second window of the same teller
  cannot replace it. The withdrawal code is never written.
- The window lists the unresolved operations of the teller (`myUnresolvedOperations`), also from
  other devices and closed tills, and sends one again. It hides while the local notice is shown.
- The withdrawal code of the member lives only in the state of the page.

## Commands

```bash
pnpm --filter @solidariaplus/teller-features test
pnpm --filter @solidariaplus/web e2e --project teller
```
