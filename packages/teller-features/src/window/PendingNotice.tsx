import { Box, Button, Stack, Typography } from "@mui/material";
import { ConfirmDialog, NoticeBanner, SurfaceCard } from "@solidariaplus/ui";
import { useState } from "react";
import { Link as RouterLink } from "react-router";
import { canSend, operationTotal } from "./operation";
import type { Pending } from "./usePendingOperation";

const NAMES = { deposit: "Depósito", collection: "Cobro", withdrawal: "Retiro" } as const;

/** Replaces the form until the teller knows what happened with the money. */
export function PendingNotice({
  pending: { operation, memberNumber },
  sending,
  onRetry,
  onDismiss,
}: {
  readonly pending: Pending;
  readonly sending: boolean;
  onRetry(): void;
  onDismiss(): void;
}) {
  const [dismissing, setDismissing] = useState(false);
  const retriable = canSend(operation);
  return (
    <Box sx={{ maxWidth: 560 }}>
      <SurfaceCard>
        <Stack spacing={2}>
          <NoticeBanner tone="warning" title="No entregues ni recibas efectivo todavía">
            {retriable
              ? "La operación quedó pendiente de confirmar. Consultarla de nuevo no la cobra dos veces."
              : "La operación quedó pendiente de confirmar. Revisa en Operaciones si quedó registrada."}
          </NoticeBanner>
          <Box sx={{ display: "flex", justifyContent: "space-between", gap: 2 }}>
            <Typography color="text.secondary">
              {NAMES[operation.kind]} · socio {memberNumber}
            </Typography>
            <Typography sx={{ fontWeight: 600 }}>{operationTotal(operation)}</Typography>
          </Box>
          <Box sx={{ display: "flex", flexWrap: "wrap", gap: 1.5 }}>
            {retriable && (
              <Button variant="contained" onClick={onRetry} loading={sending}>
                Consultar de nuevo
              </Button>
            )}
            <Button variant="outlined" component={RouterLink} to="/operations">
              Ver operaciones
            </Button>
            {!retriable && (
              <Button variant="text" onClick={() => setDismissing(true)}>
                Ya lo verifiqué
              </Button>
            )}
          </Box>
        </Stack>
      </SurfaceCard>
      <ConfirmDialog
        open={dismissing}
        title="¿Ya revisaste la operación?"
        confirmLabel="Sí, ya lo verifiqué"
        onConfirm={onDismiss}
        onCancel={() => setDismissing(false)}
      >
        <Typography variant="body2">
          Confírmalo solo si en Operaciones viste si el retiro quedó registrado.
        </Typography>
      </ConfirmDialog>
    </Box>
  );
}
