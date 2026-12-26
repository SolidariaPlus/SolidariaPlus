import { Box } from "@mui/material";
import { PageTitle, useRemote } from "@solidariaplus/app-features";
import { BackLink } from "@solidariaplus/ui";
import { useCallback } from "react";
import { Link as RouterLink, useParams } from "react-router";
import { useContributionsApis } from "./ContributionsContext";
import { DuesView } from "./DuesView";

export function MemberDuesPage() {
  const { memberId = "" } = useParams();
  const { contributionsApi, memberApi } = useContributionsApis();
  const load = useCallback(
    () => contributionsApi.getMemberDues(memberId),
    [contributionsApi, memberId],
  );
  const loadMember = useCallback(() => memberApi.getMember(memberId), [memberApi, memberId]);
  const member = useRemote(loadMember, `member:${memberId}`);

  return (
    <Box sx={{ maxWidth: 800 }}>
      <BackLink component={RouterLink} to={`/members/${memberId}`}>
        Volver al registro del socio
      </BackLink>
      <Box sx={{ mt: 2 }}>
        <PageTitle
          title={member.data ? `Cuotas del socio ${member.data.memberNumber}` : "Cuotas del socio"}
        />
      </Box>
      <DuesView key={memberId} load={load} cacheKey={`contributions:dues:${memberId}`} />
    </Box>
  );
}
