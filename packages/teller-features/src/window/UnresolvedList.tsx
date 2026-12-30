import { Box, Button, Stack, Typography } from "@mui/material";
import { formatDateTime } from "@solidariaplus/app-features";
import { formatCents } from "@solidariaplus/savings-api";
import { operationLabel, type TellerTransaction } from "@solidariaplus/teller-api";
import { SurfaceCard } from "@solidariaplus/ui";
import { colors } from "@solidariaplus/ui/tokens";

/** What MS-03 has not answered, from any device or till of this teller. */
export function UnresolvedList({
  operations,
  sendingId,
  onResend,
}: {
  readonly operations: readonly TellerTransaction[];
  readonly sendingId: string | undefined;
  onResend(transactionId: string): void;
}) {
  return (
    <Box component="section" aria-labelledby="unresolved-title">
      <SurfaceCard>
        <Stack spacing={1.5}>
          <Typography id="unresolved-title" variant="h3" component="h2">
            Operaciones sin resolver
          </Typography>
          <Typography variant="body2" color="text.secondary">
            No entregues el efectivo de un retiro hasta ver su comprobante. Consultar de nuevo no
            cobra dos veces.
          </Typography>
          {operations.map(({ receipt, memberReference }) => (
            <Box
              key={receipt.transactionId}
              sx={{
                display: "flex",
                flexWrap: "wrap",
                gap: 1.5,
                alignItems: "center",
                justifyContent: "space-between",
                pt: 1.5,
                borderTop: `1px solid ${colors.borderSubtle}`,
              }}
            >
              <Box>
                <Typography sx={{ fontWeight: 600 }}>
                  {operationLabel(receipt)} · socio {memberReference}
                </Typography>
                <Typography variant="body2" color="text.secondary">
                  {formatDateTime(receipt.recordedAt)}
                </Typography>
              </Box>
              <Box sx={{ display: "flex", gap: 2, alignItems: "center" }}>
                <Typography sx={{ fontWeight: 600 }}>{formatCents(receipt.total)}</Typography>
                <Button
                  variant="outlined"
                  loading={sendingId === receipt.transactionId}
                  disabled={sendingId !== undefined}
                  onClick={() => onResend(receipt.transactionId)}
                >
                  Consultar de nuevo
                </Button>
              </Box>
            </Box>
          ))}
        </Stack>
      </SurfaceCard>
    </Box>
  );
}
