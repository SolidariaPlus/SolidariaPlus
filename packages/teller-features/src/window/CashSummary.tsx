import { Box, Button, Stack, Typography } from "@mui/material";
import { parseAmountToCents } from "@solidariaplus/contributions-api";
import { formatCents } from "@solidariaplus/savings-api";
import { FormField, SurfaceCard } from "@solidariaplus/ui";
import { useState } from "react";

/** The total of the operation and the cash that the member hands over. */
export function CashSummary({
  total,
  onReview,
}: {
  /** Undefined while the amounts are not valid. */
  readonly total: number | undefined;
  onReview(cashReceived: number): void;
}) {
  const [cash, setCash] = useState("");
  const received = parseAmountToCents(cash);
  const matches = total !== undefined && received === total;
  return (
    <SurfaceCard>
      <Stack
        component="form"
        noValidate
        spacing={2}
        onSubmit={(event) => {
          event.preventDefault();
          if (matches) onReview(total);
        }}
      >
        <Box aria-live="polite">
          <Typography variant="body2" color="text.secondary">
            Total a cobrar
          </Typography>
          <Typography
            component="p"
            variant="h1"
            sx={{ fontSize: 40, fontVariantNumeric: "tabular-nums", overflowWrap: "anywhere" }}
          >
            {formatCents(total ?? 0)}
          </Typography>
        </Box>
        <FormField
          label="Efectivo recibido"
          value={cash}
          autoComplete="off"
          helperText="Debe coincidir con el total."
          onChange={(event) => setCash(event.target.value)}
          inputProps={{ inputMode: "decimal" }}
        />
        <Button type="submit" variant="contained" disabled={!matches}>
          Revisar y cobrar
        </Button>
      </Stack>
    </SurfaceCard>
  );
}
