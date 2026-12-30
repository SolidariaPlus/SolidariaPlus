import { Box, Button, Stack, Typography } from "@mui/material";
import { PageTitle, satisfies, useAuth, useRemote } from "@solidariaplus/app-features";
import { businessDate } from "@solidariaplus/savings-api";
import type { TellerTransaction, TransactionFilter } from "@solidariaplus/teller-api";
import { FormField, LoadingBlock, NoticeBanner, SurfaceCard } from "@solidariaplus/ui";
import { useCallback, useState } from "react";
import { CAN_OPERATE_TILL } from "../access";
import { ErrorNotice } from "../ErrorNotice";
import { useTellerApis } from "../TellerContext";
import { usePaged } from "../usePaged";
import { ReversalRequestDialog } from "./ReversalRequestDialog";
import { TransactionsTable } from "./TransactionsTable";

/** The teller reads a masked reference; the Board reads the whole identifier. */
const memberText = (reference: string) =>
  reference.startsWith("****") ? reference : `…${reference.slice(-4)}`;

const reversible = ({ receipt, reversal }: TellerTransaction) =>
  receipt.status === "COMPLETED" && receipt.kind === "OPERATION" && !reversal;

export function OperationsPage() {
  const { claims } = useAuth();
  return satisfies(claims, CAN_OPERATE_TILL) ? <SessionOperations /> : <DayOperations />;
}

function SessionOperations() {
  const { tellerApi } = useTellerApis();
  const load = useCallback(
    async () => ({ session: await tellerApi.getMyOpenSession() }),
    [tellerApi],
  );
  const { data, error, reload } = useRemote(load);
  const sessionId = data?.session?.sessionId;

  return (
    <>
      <PageTitle title="Operaciones" description="Lo registrado en tu turno." />
      {error !== undefined && <ErrorNotice error={error} onRetry={reload} />}
      {!data && error === undefined && <LoadingBlock label="Consultando tu caja…" height={240} />}
      {data && !sessionId && (
        <NoticeBanner tone="info" title="No tienes una caja abierta.">
          Las operaciones del turno aparecen cuando se abre tu caja.
        </NoticeBanner>
      )}
      {sessionId && <Operations sessionId={sessionId} canRequest />}
    </>
  );
}

function DayOperations() {
  const [date, setDate] = useState(() => businessDate(new Date()));
  return (
    <>
      <PageTitle title="Operaciones" description="Lo registrado en ventanilla en un día." />
      <Stack spacing={2}>
        <Box sx={{ maxWidth: 220 }}>
          <FormField
            label="Fecha"
            type="date"
            value={date}
            onChange={(event) => setDate(event.target.value)}
          />
        </Box>
        {date && <Operations businessDate={date} />}
      </Stack>
    </>
  );
}

function Operations({
  sessionId,
  businessDate: date,
  canRequest = false,
}: TransactionFilter & { readonly canRequest?: boolean }) {
  const { tellerApi } = useTellerApis();
  const load = useCallback(
    (after?: string) =>
      tellerApi.listTransactions(sessionId ? { sessionId } : { businessDate: date ?? "" }, after),
    [tellerApi, sessionId, date],
  );
  const { items, error, loading, hasMore, loadMore, reload } = usePaged(load);
  const [reversing, setReversing] = useState<TellerTransaction>();

  if (!items) {
    return error === undefined ? (
      <LoadingBlock label="Consultando las operaciones…" height={240} />
    ) : (
      <ErrorNotice error={error} onRetry={reload} />
    );
  }
  return (
    <Stack spacing={2}>
      <SurfaceCard>
        {items.length === 0 ? (
          <Typography color="text.secondary">No hay operaciones.</Typography>
        ) : (
          <TransactionsTable
            rows={items}
            memberText={memberText}
            {...(canRequest && {
              action: (row: TellerTransaction) =>
                reversible(row) && (
                  <Button size="small" variant="text" onClick={() => setReversing(row)}>
                    Pedir reverso
                  </Button>
                ),
            })}
          />
        )}
      </SurfaceCard>
      {error !== undefined && <ErrorNotice error={error} onRetry={loadMore} />}
      {hasMore && (
        <Button variant="outlined" onClick={loadMore} loading={loading} sx={{ alignSelf: "start" }}>
          Ver más
        </Button>
      )}
      {reversing && (
        <ReversalRequestDialog
          row={reversing}
          onClose={() => setReversing(undefined)}
          onRequested={() => {
            setReversing(undefined);
            reload();
          }}
        />
      )}
    </Stack>
  );
}
