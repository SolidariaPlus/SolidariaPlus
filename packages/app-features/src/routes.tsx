import { Navigate, Route } from "react-router";
import { IssueActivationCodePage } from "./features/activation-codes/IssueActivationCodePage";
import {
  CAN_ISSUE_ACTIVATION_CODES,
  CAN_LIST_MEMBERS,
  CAN_REGISTER_CANDIDATES,
  CAN_RESET_STAFF_AUTHENTICATOR,
  CAN_VIEW_MEMBER,
  ROLE_DASHBOARDS,
  dashboardPathForRoles,
} from "./features/auth/access/roles";
import { RequireAuth } from "./features/auth/components/RequireAuth";
import { useAuth } from "./features/auth/hooks/useAuth";
import { ForbiddenPage } from "./features/home/ForbiddenPage";
import { HomePage } from "./features/home/HomePage";
import { MemberDetailPage } from "./features/members/MemberDetailPage";
import { MembersPage } from "./features/members/MembersPage";
import { RegisterCandidatePage } from "./features/members/RegisterCandidatePage";
import { ResetAuthenticatorPage } from "./features/staff-authenticator/ResetAuthenticatorPage";

export interface ProtectedRoutesOptions {
  readonly sessionStorage?: Storage;
}

function DashboardEntry({ sessionStorage }: ProtectedRoutesOptions) {
  const { claims } = useAuth();
  const dashboardPath = dashboardPathForRoles(claims?.roles ?? []);

  if (dashboardPath) return <Navigate to={dashboardPath} replace />;
  return <HomePage storage={sessionStorage} />;
}

/**
 * Every screen behind a session, shared by the web and desktop clients. It is a function and not a
 * component because `<Routes>` only accepts `<Route>` elements and fragments as children.
 */
export function protectedRoutes({ sessionStorage }: ProtectedRoutesOptions = {}) {
  return (
    <>
      <Route
        path="/"
        element={
          <RequireAuth>
            <DashboardEntry sessionStorage={sessionStorage} />
          </RequireAuth>
        }
      />
      {ROLE_DASHBOARDS.map(({ role, path, title }) => (
        <Route
          key={path}
          path={path}
          element={
            <RequireAuth requirement={{ roles: [role] }}>
              <HomePage storage={sessionStorage} title={title} dashboardRole={role} />
            </RequireAuth>
          }
        />
      ))}
      <Route
        path="/members"
        element={
          <RequireAuth requirement={CAN_LIST_MEMBERS}>
            <MembersPage />
          </RequireAuth>
        }
      />
      <Route
        path="/members/new"
        element={
          <RequireAuth requirement={CAN_REGISTER_CANDIDATES}>
            <RegisterCandidatePage />
          </RequireAuth>
        }
      />
      <Route
        path="/members/:memberId"
        element={
          <RequireAuth requirement={CAN_VIEW_MEMBER}>
            <MemberDetailPage />
          </RequireAuth>
        }
      />
      <Route
        path="/activation-codes/new"
        element={
          <RequireAuth requirement={CAN_ISSUE_ACTIVATION_CODES}>
            <IssueActivationCodePage />
          </RequireAuth>
        }
      />
      <Route
        path="/staff/authenticator-resets"
        element={
          <RequireAuth requirement={CAN_RESET_STAFF_AUTHENTICATOR}>
            <ResetAuthenticatorPage />
          </RequireAuth>
        }
      />
      <Route
        path="/forbidden"
        element={
          <RequireAuth>
            <ForbiddenPage />
          </RequireAuth>
        }
      />
      <Route path="*" element={<Navigate to="/" replace />} />
    </>
  );
}
