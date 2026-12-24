import {
  Box,
  Button,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  Typography,
} from "@mui/material";
import { formatCents, formatDateTime, useRemote } from "@solidariaplus/app-features";
import {
  STATEMENT_MOVEMENT_LIMIT,
  type AccountStatement,
  type MovementType,
  type SavingsAccount,
  type StatementPeriod,
} from "@solidariaplus/savings-api";
import { FormField, LoadingBlock, NoticeBanner, SurfaceCard } from "@solidariaplus/ui";
import { colors } from "@solidariaplus/ui/tokens";
import { useCallback, useState, type FormEvent } from "react";
import { useSearchParams } from "react-router";
import { NOT_INSURED_NOTICE, SavingsError } from "./components";
import { periodFrom, presetPeriods } from "./period";
import { useSavingsApis } from "./SavingsContext";

const TYPE_LABELS: Readonly<Record<MovementType, string>> = {
  CREDIT: "Depósito o abono",
  DEBIT: "Retiro o débito",
  INTEREST: "Interés acreditado",
};

const businessDay = (date: string) => date.split("-").reverse().join("/");

function PeriodForm({
  period,
  onChange,
}: {
  readonly period: StatementPeriod;
  readonly onChange: (next: StatementPeriod) => void;
}) {
  const [from, setFrom] = useState(period.from);
  const [to, setTo] = useState(period.to);
  const invalid = from !== "" && to !== "" && from > to;

  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (from && to && !invalid) onChange({ from, to });
  };

  return (
    <Stack spacing={2}>
      <Stack direction="row" useFlexGap sx={{ flexWrap: "wrap", gap: 1 }}>
        {presetPeriods().map(({ label, ...preset }) => {
          const selected = preset.from === period.from && preset.to === period.to;
          return (
            <Button
              key={label}
              variant={selected ? "contained" : "outlined"}
              aria-pressed={selected}
              onClick={() => onChange(preset)}
            >
              {label}
            </Button>
          );
        })}
      </Stack>
      <Box
        component="form"
        onSubmit={submit}
        noValidate
        sx={{
          display: "grid",
          gap: 1.5,
          alignItems: "start",
          gridTemplateColumns: { xs: "1fr", sm: "minmax(0, 200px) minmax(0, 200px) auto" },
        }}
      >
        <FormField
          label="Desde"
          type="date"
          value={from}
          onChange={(event) => setFrom(event.target.value)}
        />
        <FormField
          label="Hasta"
          type="date"
          value={to}
          errorText={invalid ? "No puede ser anterior a la fecha inicial." : undefined}
          onChange={(event) => setTo(event.target.value)}
        />
        <Button
          type="submit"
          variant="outlined"
          sx={{ mt: { sm: 3.5 }, justifySelf: { sm: "start" } }}
        >
          Consultar periodo
        </Button>
      </Box>
    </Stack>
  );
}

function BalanceRow({ label, value }: { readonly label: string; readonly value: string }) {
  return (
    <TableRow sx={{ bgcolor: colors.surfaceMuted }}>
      <TableCell component="th" scope="row" colSpan={2} sx={{ fontWeight: 600 }}>
        {label}
      </TableCell>
      <TableCell align="right" sx={{ fontWeight: 700, whiteSpace: "nowrap" }}>
        {value}
      </TableCell>
    </TableRow>
  );
}

/** Movements in order, with the balance after each one, like the pages of a passbook. */
function Passbook({
  statement,
  currencyCode,
}: {
  readonly statement: AccountStatement;
  readonly currencyCode: string;
}) {
  const money = (cents: number) => formatCents(cents, currencyCode);
  const signed = (cents: number) => `${cents < 0 ? "−" : "+"}${money(Math.abs(cents))}`;
  const rows = statement.movements.map((movement, index) => ({
    movement,
    balance: statement.movements
      .slice(0, index + 1)
      .reduce((sum, { amount }) => sum + amount, statement.openingBalance),
  }));

  return (
    <TableContainer>
      <Table
        size="small"
        aria-label="Movimientos"
        sx={{ fontVariantNumeric: "tabular-nums", "& td, & th": { px: { xs: 1, sm: 2 } } }}
      >
        <TableHead>
          <TableRow>
            <TableCell>Movimiento</TableCell>
            <TableCell align="right">Monto</TableCell>
            <TableCell align="right">Saldo</TableCell>
          </TableRow>
        </TableHead>
        <TableBody>
          <BalanceRow label="Saldo inicial" value={money(statement.openingBalance)} />
          {rows.map(({ movement, balance }) => (
            <TableRow key={movement.movementId} hover>
              <TableCell>
                <Typography variant="body2" sx={{ fontWeight: 600 }}>
                  {TYPE_LABELS[movement.type]}
                </Typography>
                <Typography variant="caption" component="p">
                  {formatDateTime(movement.recordedAt)}
                  {movement.descriptionCode && `. Ref. ${movement.descriptionCode}`}
                </Typography>
              </TableCell>
              <TableCell
                align="right"
                sx={{
                  whiteSpace: "nowrap",
                  fontWeight: 600,
                  color: movement.amount < 0 ? colors.text : colors.success,
                }}
              >
                {signed(movement.amount)}
              </TableCell>
              <TableCell align="right" sx={{ whiteSpace: "nowrap" }}>
                {money(balance)}
              </TableCell>
            </TableRow>
          ))}
          <BalanceRow label="Saldo final del periodo" value={money(statement.closingBalance)} />
        </TableBody>
      </Table>
    </TableContainer>
  );
}

/** RF-03-08: statement of a period, with the opening, current and closing balances. */
export function Statement({ account }: { readonly account: SavingsAccount }) {
  const { savingsApi } = useSavingsApis();
  const [params, setParams] = useSearchParams();
  const { from, to } = periodFrom(params);
  const { accountId } = account;
  const load = useCallback(
    () => savingsApi.getStatement(accountId, { from, to }),
    [savingsApi, accountId, from, to],
  );
  const { data, error, loading, reload } = useRemote(
    load,
    `savings:statement:${accountId}:${from}:${to}`,
  );

  // Replaced, so that going back leaves the statement instead of walking through every period.
  const changePeriod = (next: StatementPeriod) => {
    setParams({ from: next.from, to: next.to }, { replace: true });
    if (next.from === from && next.to === to) reload();
  };

  return (
    <SurfaceCard>
      <Stack spacing={2.5}>
        <Box>
          <Typography variant="h2">Estado de cuenta</Typography>
          <Typography variant="body2" color="text.secondary" role="status">
            Del {businessDay(from)} al {businessDay(to)}.{data && loading && " Actualizando…"}
          </Typography>
        </Box>
        <PeriodForm key={`${from}:${to}`} period={{ from, to }} onChange={changePeriod} />
        {error ? <SavingsError error={error} onRetry={reload} /> : null}
        {!data && !error && <LoadingBlock label="Cargando movimientos…" height={240} />}
        {data && !error && (
          <>
            <Passbook statement={data} currencyCode={account.currencyCode} />
            {data.movements.length === 0 && (
              <Typography variant="body2" color="text.secondary">
                No hubo movimientos en este periodo. Prueba con otras fechas.
              </Typography>
            )}
            {data.movements.length >= STATEMENT_MOVEMENT_LIMIT && (
              <NoticeBanner tone="warning">
                Se muestran los primeros {STATEMENT_MOVEMENT_LIMIT} movimientos. Elige un periodo
                más corto para ver el resto.
              </NoticeBanner>
            )}
          </>
        )}
        <NoticeBanner tone="neutral">{NOT_INSURED_NOTICE}</NoticeBanner>
      </Stack>
    </SurfaceCard>
  );
}
