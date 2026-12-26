import { Box, Button, Stack, Typography } from "@mui/material";
import { satisfies, useAuth, useRemote } from "@solidariaplus/app-features";
import { formatCents } from "@solidariaplus/contributions-api";
import type { MemberPanelProps } from "@solidariaplus/members-features";
import { LoadingBlock, SurfaceCard } from "@solidariaplus/ui";
import { useCallback } from "react";
import { Link as RouterLink } from "react-router";
import { CAN_VIEW_MEMBER_DUES } from "./access";
import { ContributionsError } from "./components";
import { useContributionsApis } from "./ContributionsContext";
import { ArrearsNotice } from "./DuesView";

function DuesSummary({ memberId }: MemberPanelProps) {
  const { contributionsApi } = useContributionsApis();
  const load = useCallback(
    () => contributionsApi.getMemberDues(memberId),
    [contributionsApi, memberId],
  );
  const { data, error, reload } = useRemote(load, `contributions:dues:${memberId}`);

  if (error) return <ContributionsError error={error} onRetry={reload} />;
  if (!data) return <LoadingBlock label="Consultando las cuotas…" height={150} />;

  return (
    <SurfaceCard>
      <Stack spacing={1.5} sx={{ alignItems: "flex-start" }}>
        <Typography variant="h3" component="h2">
          Cuotas
        </Typography>
        <ArrearsNotice arrears={data.arrears} />
        <Box>
          <Typography variant="body2" color="text.secondary">
            Total pendiente
          </Typography>
          <Typography variant="h2" component="p" sx={{ fontVariantNumeric: "tabular-nums" }}>
            {formatCents(data.totalOutstanding)}
          </Typography>
        </Box>
        <Button component={RouterLink} to={`/members/${memberId}/dues`} variant="outlined">
          Ver cuotas
        </Button>
      </Stack>
    </SurfaceCard>
  );
}

/** RF-04-11: the dues of a member inside their register page, for the roles that may read them. */
export function MemberDuesPanel({ memberId }: MemberPanelProps) {
  const { claims } = useAuth();
  return satisfies(claims, CAN_VIEW_MEMBER_DUES) ? <DuesSummary memberId={memberId} /> : null;
}
