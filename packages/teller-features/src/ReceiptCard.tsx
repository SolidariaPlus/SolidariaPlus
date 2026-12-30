import { Box, Chip, GlobalStyles, Stack, Typography } from "@mui/material";
import { formatDateTime } from "@solidariaplus/app-features";
import { formatCents } from "@solidariaplus/savings-api";
import {
  operationLabel,
  PURPOSE_LABELS,
  TRANSACTION_STATUS_LABELS,
  type Receipt,
} from "@solidariaplus/teller-api";
import { StatusBadge, SurfaceCard } from "@solidariaplus/ui";
import { colors, fontFamilies } from "@solidariaplus/ui/tokens";
import type { ReactNode } from "react";
import { signedTotal } from "./money";

/** Printing a page with a receipt prints the receipt alone. */
const PRINT_ONLY_RECEIPT = {
  "@media print": {
    "body *": { visibility: "hidden" },
    "[data-receipt], [data-receipt] *": { visibility: "visible" },
    "[data-receipt]": { position: "absolute", inset: "0 0 auto 0" },
    "[data-receipt] button": { display: "none" },
  },
} as const;

export function ReceiptCard({
  receipt,
  children,
}: {
  readonly receipt: Receipt;
  readonly children?: ReactNode;
}) {
  const name = `Comprobante ${receipt.folio ?? "sin folio"}`;
  return (
    <Box component="section" aria-label={name} data-receipt>
      <GlobalStyles styles={PRINT_ONLY_RECEIPT} />
      <SurfaceCard>
        <Stack spacing={2}>
          <Stack direction="row" spacing={1.5} sx={{ alignItems: "center" }}>
            <StatusBadge tone={receipt.status === "COMPLETED" ? "success" : "warning"} />
            <Box sx={{ minWidth: 0 }}>
              <Typography variant="h3" component="h2">
                {operationLabel(receipt)}
              </Typography>
              <Typography variant="body2" color="text.secondary">
                {name} · {formatDateTime(receipt.recordedAt)}
              </Typography>
            </Box>
          </Stack>
          {receipt.status !== "COMPLETED" && (
            <Chip
              label={TRANSACTION_STATUS_LABELS[receipt.status]}
              size="small"
              sx={{ alignSelf: "flex-start" }}
            />
          )}
          <Typography variant="h1" component="p" sx={{ fontVariantNumeric: "tabular-nums" }}>
            {signedTotal(receipt)}
          </Typography>
          <Box component="dl" sx={{ m: 0 }}>
            {receipt.items.map((item, index) => (
              <Box
                key={index}
                sx={{
                  display: "flex",
                  justifyContent: "space-between",
                  gap: 1,
                  py: 1,
                  borderBottom: `1px solid ${colors.borderSubtle}`,
                }}
              >
                <Typography component="dt" variant="body2" color="text.secondary">
                  {PURPOSE_LABELS[item.purpose]}
                </Typography>
                <Typography
                  component="dd"
                  variant="body2"
                  sx={{ m: 0, fontWeight: 600, fontVariantNumeric: "tabular-nums" }}
                >
                  {formatCents(item.amount)}
                </Typography>
              </Box>
            ))}
          </Box>
          {receipt.verificationCode && (
            <Box>
              <Typography variant="body2" color="text.secondary">
                Código de verificación
              </Typography>
              <Typography
                sx={{ fontFamily: fontFamilies.mono, fontSize: 13, overflowWrap: "anywhere" }}
              >
                {receipt.verificationCode}
              </Typography>
            </Box>
          )}
          {children}
        </Stack>
      </SurfaceCard>
    </Box>
  );
}
