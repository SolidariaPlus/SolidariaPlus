import { Button, Stack } from "@mui/material";
import { satisfies, useAuth, useRemote } from "@solidariaplus/app-features";
import type { Member } from "@solidariaplus/member-api";
import { RESTRICTION_LABELS } from "@solidariaplus/members-features";
import type { SavingsAccount } from "@solidariaplus/savings-api";
import { LoadingBlock, NoticeBanner } from "@solidariaplus/ui";
import { useCallback } from "react";
import { CAN_REBUILD_ACCOUNT } from "./access";
import { BalancePanel } from "./BalancePanel";
import { isMissingAccount, SavingsError } from "./components";
import { RebuildCard } from "./RebuildCard";
import { useSavingsApis } from "./SavingsContext";
import { Statement } from "./Statement";

/** RF-03-06: says why the member cannot move money, before anyone tries at the window. */
function TransactionRight({ member }: { readonly member: Member | undefined }) {
  if (!member || member.eligibility.canTransact) return null;
  const reasons = member.eligibility.restrictions.map((code) => RESTRICTION_LABELS[code]);
  return (
    <NoticeBanner tone="warning" title="No se permiten movimientos en esta cuenta">
      {reasons.length > 0
        ? `Motivo: ${reasons.join(", ").toLowerCase()}.`
        : "El registro de socios no autoriza transacciones."}
    </NoticeBanner>
  );
}

export interface AccountViewProps {
  readonly loadAccount: () => Promise<SavingsAccount>;
  readonly loadMember: () => Promise<Member>;
  /** Present when staff look at the account of a member. */
  readonly memberId?: string;
}

export function AccountView({ loadAccount, loadMember, memberId }: AccountViewProps) {
  const { claims } = useAuth();
  const owner = memberId ?? "me";
  const account = useRemote(loadAccount, `savings:account:${owner}`);
  const member = useRemote(loadMember, memberId ? `member:${memberId}` : "members:me");

  if (isMissingAccount(account.error)) {
    return (
      <Stack spacing={1.5} sx={{ alignItems: "flex-start" }}>
        <NoticeBanner tone="info" title="Todavía no hay una cuenta de ahorros">
          La cuenta se abre sola, con saldo cero, cuando la Junta admite al socio. Si la admisión es
          reciente, espera unos segundos.
        </NoticeBanner>
        <Button variant="outlined" onClick={account.reload}>
          Volver a consultar
        </Button>
      </Stack>
    );
  }
  if (account.error) return <SavingsError error={account.error} onRetry={account.reload} />;
  if (!account.data) return <LoadingBlock label="Consultando la cuenta…" height={520} />;

  return (
    <Stack spacing={2}>
      <TransactionRight member={member.data} />
      <BalancePanel account={account.data} updating={account.loading} />
      <Statement account={account.data} />
      {memberId && satisfies(claims, CAN_REBUILD_ACCOUNT) && (
        <RebuildCard account={account.data} memberId={memberId} onRebuilt={account.reload} />
      )}
    </Stack>
  );
}

export function useOwnAccountLoaders() {
  const { savingsApi, memberApi } = useSavingsApis();
  const loadAccount = useCallback(() => savingsApi.getMyAccount(), [savingsApi]);
  const loadMember = useCallback(() => memberApi.getMyMembership(), [memberApi]);
  return { loadAccount, loadMember };
}
