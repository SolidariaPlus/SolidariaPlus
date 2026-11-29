import {
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Stack,
  Typography,
} from "@mui/material";
import { useAuth } from "../auth/hooks/useAuth";

export function SignOutDialog({
  open,
  onClose,
}: {
  readonly open: boolean;
  readonly onClose: () => void;
}) {
  const { signOut } = useAuth();
  const [scope, setScope] = React.useState<"current" | "all">("current");
  const [loading, setLoading] = React.useState(false);

  const handleConfirm = async () => {
    setLoading(true);
    try {
      await signOut(scope);
      onClose();
    } catch (error) {
      console.error("Sign out failed:", error);
    } finally {
      setLoading(false);
    }
  };

  return (
    <Dialog open={open} onClose={onClose} maxWidth="sm" fullWidth>
      <DialogTitle>Cerrar sesión</DialogTitle>
      <DialogContent>
        <Stack spacing={2}>
          <Typography variant="body1">
            ¿Quieres cerrar solo esta sesión o todas las sesiones activas?
          </Typography>
          <Stack direction="column" spacing={1.5} sx={{ mt: 1 }}>
            <label>
              <input
                type="radio"
                checked={scope === "current"}
                onChange={() => setScope("current")}
              />
              Solo esta sesión
            </label>
            <label>
              <input type="radio" checked={scope === "all"} onChange={() => setScope("all")} />
              Todas las sesiones (todos los dispositivos)
            </label>
          </Stack>
        </Stack>
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose} disabled={loading}>
          Cancelar
        </Button>
        <Button variant="contained" onClick={handleConfirm} disabled={loading} loading={loading}>
          Cerrar sesión
        </Button>
      </DialogActions>
    </Dialog>
  );
}

import React from "react";
