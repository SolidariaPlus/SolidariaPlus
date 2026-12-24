import { Box } from "@mui/material";
import { PageTitle, useRemote } from "@solidariaplus/app-features";
import { BackLink } from "@solidariaplus/ui";
import { useCallback } from "react";
import { Link as RouterLink, useParams } from "react-router";
import { AccountView } from "./AccountView";
import { useSavingsApis } from "./SavingsContext";

export function MemberSavingsPage() {
  const { memberId = "" } = useParams();
  const { savingsApi, memberApi } = useSavingsApis();
  const loadAccount = useCallback(
    () => savingsApi.getAccountByMember(memberId),
    [savingsApi, memberId],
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
          title={
            member.data ? `Ahorros del socio ${member.data.memberNumber}` : "Ahorros del socio"
          }
        />
      </Box>
      <AccountView
        key={memberId}
        memberId={memberId}
        loadAccount={loadAccount}
        loadMember={loadMember}
      />
    </Box>
  );
}
