import { Fragment } from "react";
import { Navigate, Outlet, Route } from "react-router";
import { ROLE_DASHBOARDS, dashboardPathForRoles } from "./features/auth/access/roles";
import { RequireAuth } from "./features/auth/components/RequireAuth";
import { useAuth } from "./features/auth/hooks/useAuth";
import { ForbiddenPage } from "./features/home/ForbiddenPage";
import { HomePage } from "./features/home/HomePage";
import { AppShell } from "./features/shell/AppShell";
import type { AppModule } from "./modules";

export interface ProtectedRoutesOptions {
  readonly sessionStorage?: Storage;
  /** The domains of the client; their routes and home blocks are added to the core ones. */
  readonly modules?: readonly AppModule[];
}

function DashboardEntry({ sessionStorage, modules }: ProtectedRoutesOptions) {
  const { claims } = useAuth();
  const dashboardPath = dashboardPathForRoles(claims?.roles ?? []);

  if (dashboardPath) return <Navigate to={dashboardPath} replace />;
  return <HomePage storage={sessionStorage} modules={modules} />;
}

/**
 * Every screen behind a session, shared by the web and desktop clients. It is a function and not a
 * component because `<Routes>` only accepts `<Route>` elements and fragments as children.
 */
export function protectedRoutes({ sessionStorage, modules = [] }: ProtectedRoutesOptions = {}) {
  return (
    <Route
      element={
        <RequireAuth>
          <AppShell>
            <Outlet />
          </AppShell>
        </RequireAuth>
      }
    >
      <Route
        path="/"
        element={
          <RequireAuth>
            <DashboardEntry sessionStorage={sessionStorage} modules={modules} />
          </RequireAuth>
        }
      />
      {ROLE_DASHBOARDS.map(({ role, path, title }) => (
        <Route
          key={path}
          path={path}
          element={
            <RequireAuth requirement={{ roles: [role] }}>
              <HomePage
                storage={sessionStorage}
                title={title}
                dashboardRole={role}
                modules={modules}
              />
            </RequireAuth>
          }
        />
      ))}
      {modules.map(({ id, routes }) => (
        <Fragment key={id}>{routes}</Fragment>
      ))}
      <Route
        path="/forbidden"
        element={
          <RequireAuth>
            <ForbiddenPage />
          </RequireAuth>
        }
      />
      <Route path="*" element={<Navigate to="/" replace />} />
    </Route>
  );
}
