import {
  AppBar,
  Avatar,
  Box,
  IconButton,
  Menu,
  MenuItem,
  Stack,
  Toolbar,
  Typography,
  useMediaQuery,
  useTheme,
} from "@mui/material";
import { AccountCircle, ExitToApp, Settings } from "@mui/icons-material";
import { useAuth } from "../auth/hooks/useAuth";
import { SignOutDialog } from "./SignOutDialog";
import { useNavigate } from "react-router";
import type { ReactNode } from "react";

export function AppShell({ children }: { readonly children: ReactNode }) {
  const theme = useTheme();
  const isMobile = useMediaQuery(theme.breakpoints.down("md"));
  const { claims, signOut, status } = useAuth();
  const navigate = useNavigate();
  const [anchorEl, setAnchorEl] = React.useState<HTMLElement | null>(null);
  const [signOutDialogOpen, setSignOutDialogOpen] = React.useState(false);

  const handleMenuOpen = (event: React.MouseEvent<HTMLElement>) => {
    setAnchorEl(event.currentTarget);
  };

  const handleMenuClose = () => {
    setAnchorEl(null);
  };

  const handleSignOutClick = (scope: "current" | "all") => {
    handleMenuClose();
    setSignOutDialogOpen(true);
  };

  const handleSettingsClick = () => {
    handleMenuClose();
    navigate("/settings");
  };

  const userName = claims?.subject ?? "Usuario";
  const userRoles = claims?.roles ?? [];

  const getBoardFunction = () => {
    if (userRoles.includes("board")) return "Directorio";
    if (userRoles.includes("staff")) return "Personal";
    return "Socio";
  };

  return (
    <Box sx={{ display: "flex", flexDirection: "column", minHeight: "100vh" }}>
      <AppBar position="sticky" elevation={1} sx={{ zIndex: 1100 }}>
        <Toolbar>
          <Typography variant="h6" sx={{ flexGrow: 1, color: "inherit" }}>
            SolidariaPlus
          </Typography>
          <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
            <Typography
              variant="caption"
              color="text.secondary"
              sx={{ display: { sm: "block", xs: "none" } }}
            >
              {getBoardFunction()}
            </Typography>
            <IconButton onClick={handleMenuOpen} size="large" aria-label="Cuenta de usuario">
              <Avatar sx={{ width: 32, height: 32 }}>
                <AccountCircle fontSize="large" />
              </Avatar>
            </IconButton>
          </Stack>
        </Toolbar>
      </AppBar>
      <Box component="main" sx={{ flexGrow: 1, p: { xs: 2, sm: 3 } }}>
        {children}
      </Box>
      <Menu
        anchorEl={anchorEl}
        open={Boolean(anchorEl)}
        onClose={handleMenuClose}
        transformOrigin={{ horizontal: "right", vertical: "top" }}
        anchorOrigin={{ horizontal: "right", vertical: "bottom" }}
      >
        <MenuItem disabled sx={{ px: 2, py: 1 }}>
          <Stack direction="row" spacing={1} alignItems="center">
            <Avatar sx={{ width: 36, height: 36 }}>
              <AccountCircle fontSize="large" />
            </Avatar>
            <Stack>
              <Typography variant="body2" fontWeight={600}>
                {userName}
              </Typography>
            </Stack>
          </Stack>
        </MenuItem>
        <MenuItem disabled sx={{ px: 2, py: 0.5 }}>
          <Typography variant="caption" color="text.secondary">
            Rol: {getBoardFunction()}
          </Typography>
        </MenuItem>
        <MenuItem onClick={handleSettingsClick} disabled={status !== "authenticated"}>
          <Settings fontSize="small" sx={{ mr: 1 }} />
          Configuración
        </MenuItem>
        <MenuItem
          onClick={() => handleSignOutClick("current")}
          disabled={status !== "authenticated"}
        >
          <ExitToApp fontSize="small" sx={{ mr: 1 }} />
          Cerrar esta sesión
        </MenuItem>
        <MenuItem onClick={() => handleSignOutClick("all")} disabled={status !== "authenticated"}>
          <ExitToApp fontSize="small" sx={{ mr: 1 }} />
          Cerrar todas las sesiones
        </MenuItem>
      </Menu>
      <SignOutDialog open={signOutDialogOpen} onClose={() => setSignOutDialogOpen(false)} />
    </Box>
  );
}

import React from "react";
