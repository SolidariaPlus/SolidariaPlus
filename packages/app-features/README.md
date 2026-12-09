# @solidariaplus/app-features

Screens shared by the web (`apps/web`) and desktop (`apps/desktop`) clients: home by role, activation
codes, staff second factor reset, session pages, guards and the protected route tree (`protectedRoutes`).
Other domains are modules (`AppModule`): the member register is `@solidariaplus/members-features`. Each
client lists its modules in one place (`apps/web/src/app/modules.ts`) and passes them to `ModuleProviders`
and `protectedRoutes`.

Each client provides:

- an `AuthClient` to `AuthProvider` (web: redirect and cookie; desktop: IPC to the main process);
- its modules (each one takes its API client);
- its router and its own sign-in screens.

The package ships TypeScript source (no build step). `@solidariaplus/app-features/testing` has the
fakes used by the tests of both clients; the screens are covered by `apps/web/src/app/*.test.tsx` and by the tests of each module package.
