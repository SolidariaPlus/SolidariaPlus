import { Box, Button, Stack, Typography } from "@mui/material";
import { useRemote } from "@solidariaplus/app-features";
import { formatCents } from "@solidariaplus/contributions-api";
import { LoadingBlock, SurfaceCard } from "@solidariaplus/ui";
import { useCallback } from "react";
import { Link as RouterLink } from "react-router";
import { ContributionsError } from "./components";
import { useContributionsApis } from "./ContributionsContext";
import { ArrearsNotice } from "./DuesView";

/** What the member owes, on their home page. */
export function MyDuesSection() {
  const { contributionsApi } = useContributionsApis();
  const load = useCallback(() => contributionsApi.getMyDues(), [contributionsApi]);
  const { data, error, reload } = useRemote(load, "contributions:dues:me");

  if (error) return <ContributionsError error={error} onRetry={reload} />;
  if (!data) return <LoadingBlock label="Consultando tus cuotas…" height={130} />;

  return (
    <Stack spacing={1}>
      <ArrearsNotice arrears={data.arrears} />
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
              Cuotas por pagar
            </Typography>
            <Typography variant="h2" component="p" sx={{ fontVariantNumeric: "tabular-nums" }}>
              {formatCents(data.totalOutstanding)}
            </Typography>
          </Box>
          <Button component={RouterLink} to="/dues" variant="outlined">
            Ver mis cuotas
          </Button>
        </Box>
      </SurfaceCard>
    </Stack>
  );
}
