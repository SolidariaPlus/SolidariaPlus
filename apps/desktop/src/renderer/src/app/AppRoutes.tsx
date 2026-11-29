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
      { path: "settings", element: <SettingsPage /> },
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
    return <Navigate to="/signin" replace state={{ from: location }} />;
  }

  if (sessionEnd) {
    const destination = sessionEnd === "signed-out" ? "/session-ended" : "/session-expired";
    return <Navigate to={destination} replace />;
  }

  return <AppShell>{children}</AppShell>;
}

function DashboardPage() {
  const { claims } = useAuth();
  return (
    <div>
      <h1>Panel de control</h1>
      <p>Bienvenido, {claims?.subject ?? "Usuario"}</p>
      <p>Rol: {claims?.roles?.join(", ") ?? "Ninguno"}</p>
    </div>
  );
}

function SettingsPage() {
  return (
    <div>
      <h1>Configuración</h1>
      <p>Página de configuración</p>
    </div>
  );
}

export const routes: RouteObject[] = [
  ...publicRoutes,
  ...protectedRoutes,
  { path: "*", element: <Navigate to="/" replace /> },
];
