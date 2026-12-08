# @solidariaplus/app-features

Screens shared by the web (`apps/web`) and desktop (`apps/desktop`) clients: home by role, members,
candidate registration, activation codes, staff second factor reset, session pages, guards and the
protected route tree (`protectedRoutes`).

Each client provides:

- an `AuthClient` to `AuthProvider` (web: redirect and cookie; desktop: IPC to the main process);
- the two API clients to `IdentityApiProvider` and `MemberApiProvider`;
- its router and its own sign-in screens.

The package ships TypeScript source (no build step). `@solidariaplus/app-features/testing` has the
fakes used by the tests of both clients; the screens are covered by `apps/web/src/app/*.test.tsx`.
