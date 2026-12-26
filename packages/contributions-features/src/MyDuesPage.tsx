import { Box } from "@mui/material";
import { PageTitle } from "@solidariaplus/app-features";
import { useCallback } from "react";
import { useContributionsApis } from "./ContributionsContext";
import { DuesView } from "./DuesView";

export function MyDuesPage() {
  const { contributionsApi } = useContributionsApis();
  const load = useCallback(() => contributionsApi.getMyDues(), [contributionsApi]);
  return (
    <Box sx={{ maxWidth: 800 }}>
      <PageTitle
        title="Mis cuotas"
        description="Las cuotas que tienes por pagar. Se pagan en ventanilla."
      />
      <DuesView load={load} cacheKey="contributions:dues:me" />
    </Box>
  );
}
