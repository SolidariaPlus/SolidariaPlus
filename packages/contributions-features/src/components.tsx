import { Box, Button, Stack, Typography } from "@mui/material";
import { contributionsErrorMessage } from "@solidariaplus/contributions-api";
import { NoticeBanner } from "@solidariaplus/ui";
import { colors } from "@solidariaplus/ui/tokens";

export function ContributionsError({
  error,
  onRetry,
}: {
  readonly error: unknown;
  readonly onRetry: () => void;
}) {
  return (
    <Stack spacing={1.5} sx={{ alignItems: "flex-start" }}>
      <NoticeBanner tone="error">{contributionsErrorMessage(error)}</NoticeBanner>
      <Button variant="outlined" onClick={onRetry}>
        Reintentar
      </Button>
    </Stack>
  );
}

/** Label and value pairs, one per line, with the values aligned to be compared. */
export function FigureList({
  figures,
}: {
  readonly figures: readonly (readonly [term: string, value: string])[];
}) {
  return (
    <Box component="dl" sx={{ m: 0 }}>
      {figures.map(([term, value]) => (
        <Box
          key={term}
          sx={{
            display: "flex",
            flexWrap: "wrap",
            justifyContent: "space-between",
            gap: 1,
            py: 1.25,
            borderBottom: `1px solid ${colors.borderSubtle}`,
          }}
        >
          <Typography component="dt" variant="body2" color="text.secondary">
            {term}
          </Typography>
          <Typography
            component="dd"
            variant="body2"
            sx={{ m: 0, fontWeight: 600, fontVariantNumeric: "tabular-nums" }}
          >
            {value}
          </Typography>
        </Box>
      ))}
    </Box>
  );
}
