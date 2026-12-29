import { Box, Typography } from "@mui/material";
import { formatCents } from "@solidariaplus/savings-api";
import type { OpenSession } from "@solidariaplus/teller-api";
import { colors, radii } from "@solidariaplus/ui/tokens";

export function TillPanel({ session }: { readonly session: OpenSession }) {
  const figures = [
    ["Apertura", formatCents(session.openingCash)],
    ["Recibido", formatCents(session.received)],
    ["Pagado", formatCents(session.paidOut)],
    ["Sin resolver", String(session.unresolved)],
  ] as const;
  return (
    <Box
      component="section"
      aria-label="Efectivo de la caja"
      sx={{
        display: "flex",
        flexWrap: "wrap",
        alignItems: "flex-end",
        gap: { xs: 3, md: 5 },
        p: { xs: 2.5, sm: 3 },
        borderRadius: `${radii.card}px`,
        bgcolor: colors.navy,
        color: colors.onNavy,
      }}
    >
      <Box>
        <Typography variant="body2" sx={{ color: colors.onNavyMuted }}>
          Efectivo disponible
        </Typography>
        <Typography
          component="p"
          variant="h1"
          sx={{ fontSize: { xs: 32, sm: 40 }, fontVariantNumeric: "tabular-nums" }}
        >
          {formatCents(session.cashOnHand)}
        </Typography>
      </Box>
      <Box component="dl" sx={{ m: 0, display: "flex", flexWrap: "wrap", gap: 4 }}>
        {figures.map(([term, value]) => (
          <Box key={term}>
            <Typography component="dt" variant="body2" sx={{ color: colors.onNavyMuted }}>
              {term}
            </Typography>
            <Typography
              component="dd"
              variant="h2"
              sx={{ m: 0, fontVariantNumeric: "tabular-nums" }}
            >
              {value}
            </Typography>
          </Box>
        ))}
      </Box>
    </Box>
  );
}
