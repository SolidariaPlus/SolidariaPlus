import {
  Box,
  Chip,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  Typography,
} from "@mui/material";
import { formatDate, PageTitle, satisfies, useAuth, useRemote } from "@solidariaplus/app-features";
import {
  formatDay,
  formatPercent,
  rateInForce,
  SAVINGS_PRODUCT,
  type InterestRate,
} from "@solidariaplus/contributions-api";
import { LoadingBlock, SurfaceCard } from "@solidariaplus/ui";
import { useCallback } from "react";
import { CAN_SET_RATE } from "./access";
import { ContributionsError } from "./components";
import { useContributionsApis } from "./ContributionsContext";
import { RateForm } from "./RateForm";

function RateHistory({ rates }: { readonly rates: readonly InterestRate[] }) {
  const current = rateInForce(rates);
  const newestFirst = [...rates].sort((a, b) => b.effectiveFrom.localeCompare(a.effectiveFrom));
  return (
    <TableContainer>
      <Table
        size="small"
        aria-label="Historial de tasas"
        sx={{ fontVariantNumeric: "tabular-nums" }}
      >
        <TableHead>
          <TableRow>
            <TableCell>Rige desde</TableCell>
            <TableCell align="right">Tasa anual</TableCell>
          </TableRow>
        </TableHead>
        <TableBody>
          {newestFirst.map((rate) => (
            <TableRow key={rate.effectiveFrom} hover>
              <TableCell>
                <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
                  <Typography variant="body2" sx={{ fontWeight: 600 }}>
                    {formatDay(rate.effectiveFrom)}
                  </Typography>
                  {rate === current && <Chip label="Vigente" size="small" color="success" />}
                </Stack>
                <Typography variant="caption" component="p">
                  Fijada el {formatDate(rate.setAt)}
                </Typography>
              </TableCell>
              <TableCell align="right" sx={{ fontWeight: 600, whiteSpace: "nowrap" }}>
                {formatPercent(rate.annualRate)}
              </TableCell>
            </TableRow>
          ))}
        </TableBody>
      </Table>
    </TableContainer>
  );
}

/** The rates of the savings product; only the board may set a new one. */
export function RatesPage() {
  const { contributionsApi } = useContributionsApis();
  const { claims } = useAuth();
  const load = useCallback(
    () => contributionsApi.listInterestRates(SAVINGS_PRODUCT),
    [contributionsApi],
  );
  const { data, error, reload } = useRemote(load, "contributions:rates");

  return (
    <Box sx={{ maxWidth: 720 }}>
      <PageTitle
        title="Tasas de interés"
        description="Tasa anual de la cuenta de ahorros y sus cambios."
      />
      <Stack spacing={2}>
        {satisfies(claims, CAN_SET_RATE) && <RateForm onSaved={reload} />}
        {error ? <ContributionsError error={error} onRetry={reload} /> : null}
        {!data && !error && <LoadingBlock label="Consultando las tasas…" height={240} />}
        {data && !error && (
          <SurfaceCard>
            {data.length === 0 ? (
              <Typography variant="body2" color="text.secondary">
                Todavía no se ha fijado ninguna tasa.
              </Typography>
            ) : (
              <RateHistory rates={data} />
            )}
          </SurfaceCard>
        )}
      </Stack>
    </Box>
  );
}
