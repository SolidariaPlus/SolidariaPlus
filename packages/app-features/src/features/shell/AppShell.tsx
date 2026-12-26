import { Box, Link } from "@mui/material";
import { AppHeader } from "@solidariaplus/ui";
import { colors, spacing } from "@solidariaplus/ui/tokens";
import {
  createContext,
  createElement,
  useContext,
  useLayoutEffect,
  useState,
  type ComponentType,
  type ReactNode,
} from "react";
import { NavLink, useLocation, useNavigationType } from "react-router";
import { ModulesContext, type NavItem } from "../../modules";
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

export interface ShellChromeProps {
  readonly items: readonly NavItem[];
  readonly roleLabels: readonly string[];
  readonly onSignOut: () => void;
  /** The main landmark with the current screen. */
  readonly children: ReactNode;
}

/** An entry with entries below it is active only on its own screen. */
export function hasSubsections(items: readonly NavItem[], to: string): boolean {
  return items.some((other) => other.to.startsWith(`${to}/`));
}

/** Home plus the entries that the modules add for this user. */
function useNavItems(): readonly NavItem[] {
  const { claims } = useAuth();
  const modules = useContext(ModulesContext);
  return [
    { label: "Inicio", to: dashboardPathForRoles(claims?.roles ?? []) ?? "/" },
    ...modules.flatMap(({ navItems }) => navItems?.(claims) ?? []),
  ];
}

function NavigationBar({ items }: { readonly items: readonly NavItem[] }) {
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
          end={hasSubsections(items, to)}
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

function TopBarChrome({ items, roleLabels: roles, onSignOut, children }: ShellChromeProps) {
  return (
    <>
      <AppHeader
        roleLabels={roles}
        onSignOut={onSignOut}
        navigation={<NavigationBar items={items} />}
      />
      {children}
    </>
  );
}

/** How the header and navigation are drawn; a client may replace the web top bar. */
export const ShellChromeContext = createContext<ComponentType<ShellChromeProps>>(TopBarChrome);

function Shell({ children }: { readonly children: ReactNode }) {
  const { claims } = useAuth();
  const { pathname } = useLocation();
  const navigationType = useNavigationType();

  // A new screen starts at the top; going back keeps where the browser leaves it.
  useLayoutEffect(() => {
    if (navigationType === "PUSH") document.documentElement.scrollTop = 0;
  }, [pathname, navigationType]);

  const [signingOut, setSigningOut] = useState(false);
  const chrome = useContext(ShellChromeContext);
  const items = useNavItems();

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
      {createElement(chrome, {
        items,
        roleLabels: roleLabels(claims),
        onSignOut: () => setSigningOut(true),
        children: (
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
        ),
      })}
      <SignOutDialog open={signingOut} onClose={() => setSigningOut(false)} />
    </Box>
  );
}
