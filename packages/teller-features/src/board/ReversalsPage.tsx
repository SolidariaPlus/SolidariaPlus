import {
  Box,
  Button,
  Stack,
  Tab,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  Tabs,
  Typography,
} from "@mui/material";
import { PageTitle, useRemote } from "@solidariaplus/app-features";
import type { MemberManagementApi } from "@solidariaplus/member-api";
import { businessDate } from "@solidariaplus/savings-api";
import type { TellerTransaction } from "@solidariaplus/teller-api";
import { FormField, LoadingBlock, SurfaceCard } from "@solidariaplus/ui";
import { useCallback, useState } from "react";
import { ErrorNotice } from "../ErrorNotice";
import { signedTotal } from "../money";
import { useTellerApis } from "../TellerContext";
import { AuthorizeDialog } from "./AuthorizeDialog";
import { listAll, previousDay, REVERSAL_TABS } from "./reversals";
import { SessionSummaries } from "./SessionSummaries";

const FAILED_STEPS: Readonly<Record<string, string>> = {
  SAVINGS_MOVEMENT: "Falló al mover el ahorro",
  CONTRIBUTION_PAYMENT: "Falló al devolver la cuota",
  LOAN_PAYMENT: "Falló al devolver el pago del crédito",
};

export function ReversalsPage() {
  const [date, setDate] = useState(() => businessDate(new Date()));
  return (
    <>
      <PageTitle
        title="Reversos"
        description="Autoriza los reversos que pidió la ventanilla en el día elegido o el anterior."
      />
      <Stack spacing={2}>
        <Box sx={{ maxWidth: 220 }}>
          <FormField
            label="Fecha"
            type="date"
            value={date}
            onChange={(event) => setDate(event.target.value)}
          />
        </Box>
        {date && <Reversals date={date} />}
      </Stack>
    </>
  );
}

/** Member numbers by identifier; the ones that cannot be read are left out. */
async function memberNumbers(api: MemberManagementApi, rows: readonly TellerTransaction[]) {
  const ids = [...new Set(rows.map((row) => row.memberReference))];
  const found = await Promise.allSettled(ids.map((id) => api.getMember(id)));
  return new Map(
    found.flatMap((result, index) =>
      result.status === "fulfilled" && result.value
        ? [[ids[index], result.value.memberNumber] as const]
        : [],
    ),
  );
}

function Reversals({ date }: { readonly date: string }) {
  const { tellerApi, memberApi } = useTellerApis();
  const load = useCallback(async () => {
    const [chosen, before] = await Promise.all([
      listAll(tellerApi, { businessDate: date }),
      listAll(tellerApi, { businessDate: previousDay(date) }),
    ]);
    const reversals = [...chosen, ...before].filter((row) => row.reversal);
    return {
      reversals,
      numbers: await memberNumbers(memberApi, reversals),
      sessionIds: [...new Set(chosen.map((row) => row.sessionId))],
    };
  }, [tellerApi, memberApi, date]);
  const { data, error, reload } = useRemote(load);
  const [tab, setTab] = useState(0);
  const [reviewed, setReviewed] = useState<TellerTransaction>();

  if (error !== undefined) return <ErrorNotice error={error} onRetry={reload} />;
  if (!data) return <LoadingBlock label="Consultando los reversos…" height={240} />;

  const groups = REVERSAL_TABS.map(([label, statuses]) => ({
    label,
    rows: data.reversals.filter((row) => row.reversal && statuses.includes(row.reversal.status)),
  }));
  const shown = groups[tab]?.rows ?? [];

  return (
    <Stack spacing={3}>
      <SurfaceCard>
        <Tabs
          value={tab}
          onChange={(_, value: number) => setTab(value)}
          aria-label="Estado de los reversos"
          variant="scrollable"
          sx={{ mb: 2 }}
        >
          {groups.map(({ label, rows }) => (
            <Tab key={label} label={`${label} (${rows.length})`} />
          ))}
        </Tabs>
        {shown.length === 0 ? (
          <Typography color="text.secondary">No hay reversos en este estado.</Typography>
        ) : (
          <ReversalsTable rows={shown} numbers={data.numbers} onReview={setReviewed} />
        )}
      </SurfaceCard>
      {data.sessionIds.length > 0 && (
        <Box>
          <Typography variant="h2" component="h2" sx={{ mb: 1.5 }}>
            Cajas del día
          </Typography>
          <SessionSummaries sessionIds={data.sessionIds} />
        </Box>
      )}
      {reviewed && (
        <AuthorizeDialog
          row={reviewed}
          onClose={() => {
            setReviewed(undefined);
            reload();
          }}
        />
      )}
    </Stack>
  );
}

function ReversalsTable({
  rows,
  numbers,
  onReview,
}: {
  readonly rows: readonly TellerTransaction[];
  readonly numbers: ReadonlyMap<string | undefined, string>;
  onReview(row: TellerTransaction): void;
}) {
  return (
    <TableContainer>
      <Table size="small" aria-label="Reversos">
        <TableHead>
          <TableRow>
            <TableCell>Folio</TableCell>
            <TableCell>Socio</TableCell>
            <TableCell>Motivo</TableCell>
            <TableCell align="right">Valor</TableCell>
            <TableCell aria-label="Acciones" />
          </TableRow>
        </TableHead>
        <TableBody>
          {rows.map((row) => {
            const step = row.reversal?.failedStep;
            return (
              <TableRow key={row.receipt.transactionId}>
                <TableCell sx={{ whiteSpace: "nowrap" }}>{row.receipt.folio}</TableCell>
                <TableCell>{numbers.get(row.memberReference) ?? "—"}</TableCell>
                <TableCell sx={{ minWidth: 200, maxWidth: 280, overflowWrap: "anywhere" }}>
                  {row.reversal?.reason}
                  {step && (
                    <Typography variant="body2" color="error">
                      {FAILED_STEPS[step] ?? step}
                    </Typography>
                  )}
                </TableCell>
                <TableCell align="right" sx={{ fontVariantNumeric: "tabular-nums" }}>
                  {signedTotal(row.receipt)}
                </TableCell>
                <TableCell align="right">
                  {row.reversal?.status === "REQUESTED" && (
                    <Button size="small" variant="outlined" onClick={() => onReview(row)}>
                      Revisar
                    </Button>
                  )}
                </TableCell>
              </TableRow>
            );
          })}
        </TableBody>
      </Table>
    </TableContainer>
  );
}
