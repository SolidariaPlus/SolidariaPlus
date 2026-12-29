import { alpha, Box, Button, Typography } from "@mui/material";
import { formatDateTime, useRemote } from "@solidariaplus/app-features";
import { operationLabel } from "@solidariaplus/teller-api";
import { SurfaceCard } from "@solidariaplus/ui";
import { colors } from "@solidariaplus/ui/tokens";
import { useCallback } from "react";
import { Link as RouterLink } from "react-router";
import { signedTotal } from "./money";
import { useTellerApis } from "./TellerContext";

/** Sits on the navy balance panel of the member home. */
export function WithdrawBalanceButton() {
  return (
    <Button
      component={RouterLink}
      to="/withdraw"
      variant="outlined"
      sx={{
        color: colors.onNavy,
        borderColor: colors.navyAccent,
        // The theme paints outlined buttons white.
        bgcolor: "transparent",
        "&:hover": {
          borderColor: colors.onNavy,
          bgcolor: "transparent",
          backgroundImage: `linear-gradient(90deg, ${alpha(colors.onNavy, 0.24)}, ${alpha(colors.onNavy, 0.08)})`,
        },
      }}
    >
      Retirar en ventanilla
    </Button>
  );
}

export function LastReceiptSection() {
  const { tellerApi } = useTellerApis();
  const load = useCallback(() => tellerApi.listMyReceipts(), [tellerApi]);
  const { data } = useRemote(load, "teller:receipts:last");
  const receipt = data?.nodes[0];
  if (!receipt) return null;

  return (
    <Box component="section" aria-label="Último comprobante">
      <SurfaceCard>
        <Box
          sx={{
            display: "flex",
            flexWrap: "wrap",
            gap: 2,
            alignItems: "center",
            justifyContent: "space-between",
          }}
        >
          <Box>
            <Typography variant="body2" color="text.secondary">
              Último comprobante · {operationLabel(receipt)} · {receipt.folio}
            </Typography>
            <Typography variant="h2" component="p" sx={{ fontVariantNumeric: "tabular-nums" }}>
              {signedTotal(receipt)}
            </Typography>
            <Typography variant="body2" color="text.secondary">
              {formatDateTime(receipt.recordedAt)}
            </Typography>
          </Box>
          <Button component={RouterLink} to="/my-receipts" variant="outlined">
            Ver comprobantes
          </Button>
        </Box>
      </SurfaceCard>
    </Box>
  );
}
