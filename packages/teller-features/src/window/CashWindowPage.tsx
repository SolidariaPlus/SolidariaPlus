import { Box, Stack, Tab, Tabs } from "@mui/material";
import { PageTitle, useAuth, useRemote } from "@solidariaplus/app-features";
import { formatDay } from "@solidariaplus/contributions-api";
import type { Member } from "@solidariaplus/member-api";
import {
  outcomeUnknown,
  TellerApiError,
  tellerErrorMessage,
  type OpenSession,
  type Receipt,
} from "@solidariaplus/teller-api";
import { LoadingBlock, NoticeBanner, SurfaceCard } from "@solidariaplus/ui";
import { useCallback, useState } from "react";
import { ErrorNotice } from "../ErrorNotice";
import { useTellerApis } from "../TellerContext";
import { CollectionForm, DepositForm } from "./CollectionForm";
import { ConfirmOperation } from "./ConfirmOperation";
import { MemberPicker } from "./MemberPicker";
import {
  sendOperation,
  withKey,
  type Draft,
  type Operation,
  type OperationKind,
} from "./operation";
import { PendingNotice } from "./PendingNotice";
import { ReceiptResult } from "./ReceiptResult";
import { TillPanel } from "./TillPanel";
import { UnresolvedList } from "./UnresolvedList";
import { usePendingOperation, type Pending } from "./usePendingOperation";
import { WithdrawalForm } from "./WithdrawalForm";

export function CashWindowPage() {
  const { tellerApi } = useTellerApis();
  const load = useCallback(
    async () => ({ session: await tellerApi.getMyOpenSession() }),
    [tellerApi],
  );
  const { data, error, reload } = useRemote(load);
  // A new round clears everything for the next member.
  const [round, setRound] = useState(0);
  const session = data?.session;

  return (
    <>
      <PageTitle
        title="Ventanilla"
        description={
          session
            ? `Caja ${session.stationId} · turno del ${formatDay(session.businessDate)}.`
            : undefined
        }
      />
      {error !== undefined && <ErrorNotice error={error} onRetry={reload} />}
      {!data && error === undefined && <LoadingBlock label="Consultando tu caja…" height={320} />}
      {data && (
        <Stack spacing={2}>
          {session && <TillPanel session={session} />}
          <Counter
            key={round}
            session={session}
            onRecorded={reload}
            onNext={() => setRound((value) => value + 1)}
          />
        </Stack>
      )}
    </>
  );
}

const OPERATIONS = [
  ["deposit", "Depósito"],
  ["collection", "Cobro de cuotas"],
  ["withdrawal", "Retiro"],
] as const;

/** Neither of these says whether an earlier send of the same operation was recorded. */
const NOT_ABOUT_THE_OPERATION = new Set(["UNAUTHENTICATED", "FORBIDDEN"]);

const stillUnknown = (error: unknown, repeated: boolean) =>
  outcomeUnknown(error) ||
  !(error instanceof TellerApiError) ||
  (repeated && NOT_ABOUT_THE_OPERATION.has(error.code));

/** One member at the window, from their number to their receipt. */
function Counter({
  session,
  onRecorded,
  onNext,
}: {
  readonly session: OpenSession | undefined;
  onRecorded(): void;
  onNext(): void;
}) {
  const { tellerApi, memberApi } = useTellerApis();
  const { claims } = useAuth();
  const { pending, keep, hold, clear } = usePendingOperation(claims?.subject ?? "");
  const [member, setMember] = useState<Member>();
  const [tab, setTab] = useState<OperationKind>("collection");
  const [operation, setOperation] = useState<Operation>();
  const [sending, setSending] = useState(false);
  const [failure, setFailure] = useState<unknown>();
  const [receipt, setReceipt] = useState<Receipt>();
  const loadUnresolved = useCallback(() => tellerApi.listMyUnresolvedOperations(), [tellerApi]);
  const unresolved = useRemote(loadUnresolved);
  const [resending, setResending] = useState<string>();

  if (receipt) return <ReceiptResult receipt={receipt} onNext={onNext} />;

  const review = (draft: Draft) => {
    setFailure(undefined);
    setOperation(withKey(draft));
  };

  const send = async (sent: Pending, repeated: boolean) => {
    setFailure(undefined);
    if (!keep(sent)) {
      setOperation(undefined);
      return;
    }
    setSending(true);
    try {
      const recorded = await sendOperation(tellerApi, sent.operation);
      clear();
      setReceipt(recorded);
      onRecorded();
    } catch (error) {
      if (stillUnknown(error, repeated)) {
        hold(sent);
        if (repeated) setFailure(error);
        onRecorded();
        unresolved.reload();
      } else {
        clear();
        setFailure(error);
      }
    } finally {
      setSending(false);
      setOperation(undefined);
    }
  };

  const resend = async (transactionId: string) => {
    setFailure(undefined);
    setResending(transactionId);
    try {
      setReceipt(await tellerApi.resendOperation(transactionId));
    } catch (error) {
      setFailure(error);
      unresolved.reload();
    } finally {
      setResending(undefined);
      onRecorded();
    }
  };

  const others = (
    <>
      {unresolved.error !== undefined && (
        <ErrorNotice error={unresolved.error} onRetry={unresolved.reload} />
      )}
      {unresolved.data && unresolved.data.length > 0 && (
        <UnresolvedList
          operations={unresolved.data}
          sendingId={resending}
          onResend={(transactionId) => void resend(transactionId)}
        />
      )}
    </>
  );

  const notice = failure !== undefined && (
    <NoticeBanner tone="error">{tellerErrorMessage(failure)}</NoticeBanner>
  );

  if (pending) {
    return (
      <Stack spacing={2}>
        {notice}
        <PendingNotice
          pending={pending}
          sending={sending}
          onRetry={() => void send(pending, true)}
          onDismiss={clear}
        />
      </Stack>
    );
  }

  if (!session) {
    return (
      <Stack spacing={2}>
        {notice}
        {others}
        <NoticeBanner tone="info" title="No tienes una caja abierta.">
          Pide la apertura de tu caja antes de atender operaciones.
        </NoticeBanner>
      </Stack>
    );
  }

  const tabs = (
    <Tabs
      value={tab}
      onChange={(_, value: OperationKind) => setTab(value)}
      aria-label="Operación"
      variant="scrollable"
    >
      {OPERATIONS.map(([value, label]) => (
        <Tab key={value} value={value} label={label} />
      ))}
    </Tabs>
  );
  const form = member && { memberId: member.memberId, tabs, onReview: review };

  return (
    <Stack spacing={2}>
      {notice}
      {others}
      <Box
        sx={{
          display: "grid",
          gap: 2,
          alignItems: "start",
          gridTemplateColumns: { xs: "minmax(0, 1fr)", md: "minmax(0,1.65fr) minmax(0,1fr)" },
        }}
      >
        <Box sx={{ gridColumn: { md: 1 } }}>
          <SurfaceCard>
            <MemberPicker memberApi={memberApi} onSelect={setMember} />
          </SurfaceCard>
        </Box>
        {form && tab === "deposit" && <DepositForm key={form.memberId} {...form} />}
        {form && tab === "collection" && <CollectionForm key={form.memberId} {...form} />}
        {form && tab === "withdrawal" && (
          <WithdrawalForm key={form.memberId} {...form} session={session} rejection={failure} />
        )}
      </Box>
      {operation && member && (
        <ConfirmOperation
          operation={operation}
          member={member}
          pending={sending}
          onConfirm={() => void send({ operation, memberNumber: member.memberNumber }, false)}
          onCancel={() => setOperation(undefined)}
        />
      )}
    </Stack>
  );
}
