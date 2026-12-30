import { Box, Button, Chip, Stack, Typography } from "@mui/material";
import { hasSubsections, type ShellChromeProps } from "@solidariaplus/app-features";
import { BrandLogo } from "@solidariaplus/ui";
import { colors } from "@solidariaplus/ui/tokens";
import { NavLink } from "react-router";
import { MAX_SHORTCUTS, useBackNavigation, useSectionShortcuts } from "./useDesktopNavigation";

const focusRing = { outline: `3px solid ${colors.focusRing}`, outlineOffset: -3 };

/** Windows layout: a fixed side menu with a back button and one shortcut per section. */
export function SidebarChrome({ items, roleLabels, onSignOut, children }: ShellChromeProps) {
  const { canGoBack, goBack } = useBackNavigation();
  useSectionShortcuts(items);

  return (
    <Box
      sx={{
        display: "grid",
        gridTemplateColumns: { xs: "208px minmax(0, 1fr)", md: "240px minmax(0, 1fr)" },
        alignItems: "start",
        // A printed receipt carries the screen, not the menu.
        "@media print": { display: "block" },
      }}
    >
      <Stack
        component="header"
        spacing={2}
        sx={{
          position: "sticky",
          top: 0,
          height: "100dvh",
          overflowY: "auto",
          boxSizing: "border-box",
          p: 1.5,
          bgcolor: colors.surface,
          borderRight: `1px solid ${colors.borderSubtle}`,
          "@media print": { display: "none" },
        }}
      >
        <Box sx={{ px: 1, pt: 0.5 }}>
          <BrandLogo size="small" />
        </Box>
        <Button
          variant="text"
          size="small"
          disabled={!canGoBack}
          onClick={goBack}
          title="Alt + flecha izquierda"
          sx={{ justifyContent: "flex-start", minHeight: 40 }}
        >
          Atrás
        </Button>
        <Stack component="nav" aria-label="Principal" spacing={0.5} sx={{ flexGrow: 1 }}>
          {items.map(({ label, to }, index) => (
            <Box
              key={to}
              component={NavLink}
              to={to}
              end={hasSubsections(items, to)}
              aria-keyshortcuts={index < MAX_SHORTCUTS ? `Control+${index + 1}` : undefined}
              sx={{
                display: "flex",
                alignItems: "center",
                justifyContent: "space-between",
                gap: 1,
                minHeight: 40,
                px: 1.25,
                py: 0.5,
                borderRadius: "8px",
                textDecoration: "none",
                fontSize: 14,
                fontWeight: 600,
                color: colors.textMuted,
                "&:hover": { color: colors.text, bgcolor: colors.surfaceMuted },
                "&.active": { color: colors.info, bgcolor: colors.infoSurface },
                "&:focus-visible": focusRing,
              }}
            >
              {label}
              {index < MAX_SHORTCUTS && (
                <Typography
                  component="kbd"
                  aria-hidden
                  sx={{
                    display: { xs: "none", md: "inline" },
                    fontFamily: "inherit",
                    fontSize: 12,
                    fontWeight: 500,
                    color: colors.textMuted,
                    whiteSpace: "nowrap",
                  }}
                >
                  Ctrl {index + 1}
                </Typography>
              )}
            </Box>
          ))}
        </Stack>
        <Stack spacing={1}>
          {roleLabels.length > 0 && (
            <Box aria-label="Tus roles" sx={{ display: "flex", flexWrap: "wrap", gap: 0.5 }}>
              {roleLabels.map((label) => (
                <Chip key={label} label={label} size="small" />
              ))}
            </Box>
          )}
          <Button variant="outlined" size="small" onClick={onSignOut}>
            Cerrar sesión
          </Button>
        </Stack>
      </Stack>
      <Box sx={{ minWidth: 0 }}>{children}</Box>
    </Box>
  );
}
