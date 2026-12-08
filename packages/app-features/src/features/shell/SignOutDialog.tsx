import { Checkbox, FormControlLabel, Typography } from "@mui/material";
import { ConfirmDialog, NoticeBanner } from "@solidariaplus/ui";
import { useState } from "react";
import { useAuth } from "../auth/hooks/useAuth";

export interface SignOutDialogProps {
  readonly open: boolean;
  readonly onClose: () => void;
}

export function SignOutDialog({ open, onClose }: SignOutDialogProps) {
  const { signOut } = useAuth();
  const [everywhere, setEverywhere] = useState(false);
  const [pending, setPending] = useState(false);
  const [failed, setFailed] = useState(false);

  const confirm = () => {
    setPending(true);
    setFailed(false);
    signOut(everywhere ? "all" : "current")
      .catch(() => setFailed(true))
      .finally(() => setPending(false));
  };

  const cancel = () => {
    setFailed(false);
    onClose();
  };

  return (
    <ConfirmDialog
      open={open}
      title="¿Cerrar sesión?"
      confirmLabel="Cerrar sesión"
      pending={pending}
      onConfirm={confirm}
      onCancel={cancel}
    >
      <Typography variant="body2" color="text.secondary">
        Cerraremos tu sesión en este dispositivo. Tus datos quedan guardados.
      </Typography>
      {failed && (
        <NoticeBanner tone="error">
          No se pudo invalidar la sesión en el servidor. Sigues conectado; inténtalo de nuevo.
        </NoticeBanner>
      )}
      <FormControlLabel
        control={
          <Checkbox
            checked={everywhere}
            onChange={(event) => setEverywhere(event.target.checked)}
          />
        }
        label={
          <Typography variant="body2">
            <strong>En todos mis dispositivos</strong>
            <br />
            En el navegador, el teléfono y la aplicación de escritorio. Tarda unos segundos.
          </Typography>
        }
        sx={{ alignItems: "flex-start", mt: 1, "& .MuiCheckbox-root": { pt: 0.25 } }}
      />
    </ConfirmDialog>
  );
}
