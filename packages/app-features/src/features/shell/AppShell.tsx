import { Box, Link } from "@mui/material";
import { AppHeader } from "@solidariaplus/ui";
import { colors, spacing } from "@solidariaplus/ui/tokens";
import { createContext, useContext, useLayoutEffect, useState, type ReactNode } from "react";
import { NavLink, useLocation, useNavigationType } from "react-router";
import { ModulesContext } from "../../modules";
import { dashboardPathForRoles, roleLabels } from "../auth/access/roles";
import { useAuth } from "../auth/hooks/useAuth";
import { SignOutDialog } from "./SignOutDialog";

export const MAIN_CONTENT_ID = "main-content";

const InsideShell = createContext(false);

/**
 * Frame of every signed-in screen. The routes mount it once, so it stays on screen while the pages
 * change; a page that wraps itself in it again only adds its content.
 */
export function AppShell({ children }: { readonly children: ReactNode }) {
  return useContext(InsideShell) ? children : <Shell>{children}</Shell>;
}

function NavigationBar() {
  const { claims } = useAuth();
  const modules = useContext(ModulesContext);
  const items = [
    { label: "Inicio", to: dashboardPathForRoles(claims?.roles ?? []) ?? "/" },
    ...modules.flatMap(({ navItems }) => navItems?.(claims) ?? []),
  ];
  if (items.length < 2) return null;
  return (
    <Box
      component="nav"
      aria-label="Principal"
      sx={{ display: "flex", gap: 0.5, overflowX: "auto" }}
    >
      {items.map(({ label, to }) => (
        <Box
          key={to}
          component={NavLink}
          to={to}
          end={to === "/savings"}
          sx={{
            display: "inline-flex",
            alignItems: "center",
            minHeight: 44,
            px: 1.5,
            borderRadius: "8px",
            whiteSpace: "nowrap",
            textDecoration: "none",
            fontSize: 14,
            fontWeight: 600,
            color: colors.textMuted,
            "&:hover": { color: colors.text, bgcolor: colors.surfaceMuted },
            "&.active": { color: colors.info, bgcolor: colors.infoSurface },
            "&:focus-visible": { outline: `3px solid ${colors.focusRing}`, outlineOffset: -3 },
          }}
        >
          {label}
        </Box>
      ))}
    </Box>
  );
}

function Shell({ children }: { readonly children: ReactNode }) {
  const { claims } = useAuth();
  const { pathname } = useLocation();
  const navigationType = useNavigationType();

  // A new screen starts at the top; going back keeps where the browser leaves it.
  useLayoutEffect(() => {
    if (navigationType === "PUSH") document.documentElement.scrollTop = 0;
  }, [pathname, navigationType]);

  const [signingOut, setSigningOut] = useState(false);

  return (
    <Box sx={{ minHeight: "100dvh", bgcolor: colors.background }}>
      <Link
        href={`#${MAIN_CONTENT_ID}`}
        onClick={(event) => {
          event.preventDefault();
          document.getElementById(MAIN_CONTENT_ID)?.focus();
        }}
        sx={{
          position: "absolute",
          left: 16,
          top: -48,
          zIndex: 20,
          px: 2,
          py: 1,
          bgcolor: colors.surface,
          "&:focus": { top: 12 },
        }}
      >
        Saltar al contenido
      </Link>
      <AppHeader
        roleLabels={roleLabels(claims)}
        onSignOut={() => setSigningOut(true)}
        navigation={<NavigationBar />}
      />
      <Box
        component="main"
        id={MAIN_CONTENT_ID}
        tabIndex={-1}
        sx={{
          maxWidth: spacing.contentMaxWidth,
          mx: "auto",
          px: { xs: 2, sm: 3, md: 6 },
          py: { xs: 3, md: 5 },
          outline: "none",
        }}
      >
        <InsideShell value={true}>{children}</InsideShell>
      </Box>
      <SignOutDialog open={signingOut} onClose={() => setSigningOut(false)} />
    </Box>
  );
}
