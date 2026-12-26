import { Box, Button, Stack, Typography } from "@mui/material";
import {
  businessToday,
  contributionsErrorMessage,
  formatDay,
  formatPercent,
  percentToRate,
  SAVINGS_PRODUCT,
  type InterestRateInput,
} from "@solidariaplus/contributions-api";
import { ConfirmDialog, FormField, NoticeBanner, SurfaceCard } from "@solidariaplus/ui";
import { useState, type FormEvent } from "react";
import { useContributionsApis } from "./ContributionsContext";

interface Errors {
  readonly percent?: string;
  readonly effectiveFrom?: string;
}

/** RF-04-05: the board sets the annual rate that applies from a date. */
export function RateForm({ onSaved }: { readonly onSaved: () => void }) {
  const { contributionsApi } = useContributionsApis();
  const [percent, setPercent] = useState("");
  const [effectiveFrom, setEffectiveFrom] = useState(businessToday());
  const [errors, setErrors] = useState<Errors>({});
  const [confirming, setConfirming] = useState<InterestRateInput>();
  const [pending, setPending] = useState(false);
  const [saved, setSaved] = useState<string>();
  const [failure, setFailure] = useState<string>();

  const review = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setSaved(undefined);
    setFailure(undefined);
    const annualRate = percentToRate(percent);
    setErrors({
      ...(annualRate === undefined && {
        percent: "Escribe un porcentaje, por ejemplo 3,65.",
      }),
      ...(!effectiveFrom && { effectiveFrom: "Elige la fecha desde la que rige." }),
    });
    if (annualRate !== undefined && effectiveFrom) {
      setConfirming({ productCode: SAVINGS_PRODUCT, annualRate, effectiveFrom });
    }
  };

  const save = async (input: InterestRateInput) => {
    setPending(true);
    try {
      const rate = await contributionsApi.setInterestRate(input);
      setSaved(
        `La tasa de ${formatPercent(rate.annualRate)} rige desde el ${formatDay(rate.effectiveFrom)}.`,
      );
      setPercent("");
      onSaved();
    } catch (error) {
      setFailure(contributionsErrorMessage(error));
    } finally {
      setPending(false);
      setConfirming(undefined);
    }
  };

  return (
    <SurfaceCard>
      <Stack component="form" noValidate spacing={2} onSubmit={review}>
        <Typography variant="h3" component="h2">
          Fijar una tasa
        </Typography>
        {saved && <NoticeBanner tone="success">{saved}</NoticeBanner>}
        {failure && <NoticeBanner tone="error">{failure}</NoticeBanner>}
        <Box sx={{ display: "grid", gap: 2, gridTemplateColumns: { sm: "1fr 1fr" } }}>
          <FormField
            label="Tasa anual (%)"
            value={percent}
            autoComplete="off"
            helperText="Hasta 4 decimales."
            errorText={errors.percent}
            inputProps={{ inputMode: "decimal" }}
            onChange={(event) => setPercent(event.target.value)}
          />
          <FormField
            label="Rige desde"
            type="date"
            value={effectiveFrom}
            errorText={errors.effectiveFrom}
            onChange={(event) => setEffectiveFrom(event.target.value)}
          />
        </Box>
        <Button type="submit" variant="contained" sx={{ alignSelf: "flex-start" }}>
          Revisar tasa
        </Button>
      </Stack>
      <ConfirmDialog
        open={confirming !== undefined}
        title="Confirmar la tasa"
        confirmLabel="Fijar tasa"
        pending={pending}
        onCancel={() => setConfirming(undefined)}
        onConfirm={() => {
          if (confirming) void save(confirming);
        }}
      >
        {confirming && (
          <Typography variant="body2">
            La cuenta de ahorros pagará {formatPercent(confirming.annualRate)} anual desde el{" "}
            {formatDay(confirming.effectiveFrom)}.
          </Typography>
        )}
      </ConfirmDialog>
    </SurfaceCard>
  );
}
