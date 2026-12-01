import { Box, Typography } from "@mui/material";
import { DASHBOARD_TITLES, PlaceholderCard, RoleDashboard } from "@solidariaplus/ui";
import { Navigate, Outlet, type RouteObject, useLocation } from "react-router";
import { useAuth } from "../features/auth/hooks/useAuth";
import { FullPageProgress } from "@renderer/components/FullPageProgress";
import { AppShell } from "../features/shell/AppShell";
import { SignInRedirectPage } from "../features/auth/pages/SignInRedirectPage";
import { SignInErrorPage } from "../features/auth/pages/SignInErrorPage";
import { SessionEndedPage } from "../features/auth/pages/SessionEndedPages";

const publicRoutes: RouteObject[] = [
  { path: "signin", element: <SignInRedirectPage /> },
  { path: "signin-error", element: <SignInErrorPage /> },
  { path: "session-ended", element: <SessionEndedPage reason="signed-out" /> },
  { path: "session-expired", element: <SessionEndedPage reason="expired" /> },
];

const protectedRoutes: RouteObject[] = [
  {
    element: (
      <AuthenticatedLayout>
        <Outlet />
      </AuthenticatedLayout>
    ),
    children: [
      { path: "", element: <Navigate to="/dashboard" replace /> },
      { path: "dashboard", element: <DashboardPage /> },
    ],
  },
];

function AuthenticatedLayout({ children }: { readonly children: React.ReactNode }) {
  const { status, sessionEnd } = useAuth();
  const location = useLocation();

  if (status === "restoring") {
    return <FullPageProgress message="Restaurando sesión…" />;
  }

  if (status === "anonymous") {
    // An ended session must not reopen the system browser on its own.
    if (sessionEnd === "signed-out") return <Navigate to="/session-ended" replace />;
    if (sessionEnd === "expired") return <Navigate to="/session-expired" replace />;
    return <Navigate to="/signin" replace state={{ from: location }} />;
  }

  return <AppShell>{children}</AppShell>;
}

function DashboardPage() {
  const { claims } = useAuth();
  if (!claims) return null;
  const [role, ...otherRoles] = claims.roles;
  const title =
    role && otherRoles.length === 0
      ? DASHBOARD_TITLES[role as keyof typeof DASHBOARD_TITLES]
      : undefined;

  return (
    <Box>
      <Typography variant="h1" sx={{ mb: 3 }}>
        {title ?? "Tu inicio"}
      </Typography>
      <RoleDashboard subject={claims.subject} roles={claims.roles} functions={claims.functions} />
      <PlaceholderCard
        title="Tus módulos aparecerán aquí"
        description="Ahorros, créditos y caja se mostrarán según tu rol cuando estén disponibles."
      />
    </Box>
  );
}

export const routes: RouteObject[] = [
  ...publicRoutes,
  ...protectedRoutes,
  { path: "*", element: <Navigate to="/" replace /> },
];
