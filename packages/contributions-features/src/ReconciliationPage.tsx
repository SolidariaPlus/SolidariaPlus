import { Box, Stack, Typography } from "@mui/material";
import { PageTitle, useRemote } from "@solidariaplus/app-features";
import {
  formatCents,
  formatDecimalCents,
  formatMonth,
  previousMonth,
  type InterestReconciliation,
} from "@solidariaplus/contributions-api";
import { FormField, LoadingBlock, NoticeBanner, SurfaceCard } from "@solidariaplus/ui";
import { useCallback } from "react";
import { useSearchParams } from "react-router";
import { ContributionsError, FigureList } from "./components";
import { useContributionsApis } from "./ContributionsContext";

const MONTH = /^\d{4}-(0[1-9]|1[0-2])$/;

function Verdict({ result }: { readonly result: InterestReconciliation }) {
  if (Number(result.accrued) === 0 && result.credited === 0) {
    return (
      <NoticeBanner tone="info">
        No hay intereses devengados ni acreditados en ese mes.
      </NoticeBanner>
    );
  }
  return result.withinTolerance ? (
    <NoticeBanner tone="success" title="Cuadra">
      La diferencia está dentro de la tolerancia del redondeo.
    </NoticeBanner>
  ) : (
    <NoticeBanner tone="warning" title="No cuadra">
      La diferencia supera la tolerancia del redondeo. Revisa la acreditación del mes.
    </NoticeBanner>
  );
}

function Result({ month }: { readonly month: string }) {
  const { contributionsApi } = useContributionsApis();
  const load = useCallback(
    () => contributionsApi.getInterestReconciliation(month),
    [contributionsApi, month],
  );
  const { data, error, reload } = useRemote(load, `contributions:reconciliation:${month}`);

  if (error) return <ContributionsError error={error} onRetry={reload} />;
  if (!data) return <LoadingBlock label="Conciliando el mes…" height={260} />;

  return (
    <Stack spacing={2}>
      <Verdict result={data} />
      <SurfaceCard>
        <Typography variant="h3" component="h2" sx={{ mb: 1 }}>
          Intereses de {formatMonth(data.periodMonth)}
        </Typography>
        <FigureList
          figures={[
            ["Devengado día a día", formatDecimalCents(data.accrued)],
            ["Acreditado en las cuentas", formatCents(data.credited)],
            ["Diferencia (acreditado menos devengado)", formatDecimalCents(data.difference)],
            ["Tolerancia", formatDecimalCents(data.tolerance)],
          ]}
        />
      </SurfaceCard>
    </Stack>
  );
}

/** RF-04-13: accrued against credited interest of a month. The month lives in the address bar. */
export function ReconciliationPage() {
  const [params, setParams] = useSearchParams();
  const requested = params.get("month") ?? "";
  const month = MONTH.test(requested) ? requested : previousMonth();

  return (
    <Box sx={{ maxWidth: 720 }}>
      <PageTitle
        title="Conciliación de intereses"
        description="Compara lo devengado cada día con lo acreditado al cierre del mes."
      />
      <Stack spacing={2}>
        <Box sx={{ maxWidth: 240 }}>
          <FormField
            label="Mes"
            type="month"
            placeholder="AAAA-MM"
            defaultValue={month}
            onChange={(event) => {
              if (MONTH.test(event.target.value)) {
                setParams({ month: event.target.value }, { replace: true });
              }
            }}
          />
        </Box>
        <Result key={month} month={month} />
      </Stack>
    </Box>
  );
}
