import { Box, Button, Stack, Typography } from "@mui/material";
import { PageTitle } from "@solidariaplus/app-features";
import {
  businessToday,
  contributionsErrorMessage,
  formatCents,
  formatDay,
  isMinutesNumber,
  parseAmountToCents,
  type ExtraordinaryDueInput,
  type ExtraordinaryDueResult,
} from "@solidariaplus/contributions-api";
import { BackLink, ConfirmDialog, FormField, NoticeBanner, SurfaceCard } from "@solidariaplus/ui";
import { useState, type FormEvent } from "react";
import { Link as RouterLink } from "react-router";
import { useContributionsApis } from "./ContributionsContext";

const EMPTY_FORM = { amount: "", dueDate: "", minutesNumber: "", minutesDate: "" };

type Form = typeof EMPTY_FORM;
type Errors = Partial<Form>;

function validate(form: Form): { errors: Errors; input?: ExtraordinaryDueInput } {
  const amount = parseAmountToCents(form.amount);
  const errors: Errors = {
    ...(amount === undefined && { amount: "Escribe un monto mayor que cero, como 10,50." }),
    ...(!form.dueDate && { dueDate: "Elige la fecha de vencimiento." }),
    ...(!isMinutesNumber(form.minutesNumber) && {
      minutesNumber: "Escribe el número del acta, como ASM-2026/014.",
    }),
    ...((!form.minutesDate || form.minutesDate > businessToday()) && {
      minutesDate: "Elige la fecha del acta. No puede ser futura.",
    }),
  };
  if (amount === undefined || Object.keys(errors).length > 0) return { errors };
  return { errors, input: { ...form, amount } };
}

function ResultNotice({ result }: { readonly result: ExtraordinaryDueResult }) {
  if (result.alreadyIssuedCount > 0) {
    return (
      <NoticeBanner tone="info" title="Esa acta ya tenía su cuota emitida">
        No se creó ninguna cuota nueva. Socios que ya la tenían: {result.alreadyIssuedCount}.
      </NoticeBanner>
    );
  }
  return (
    <NoticeBanner tone="success" title="Cuota emitida">
      Socios que la recibieron: {result.issuedCount}.
    </NoticeBanner>
  );
}

/** RF-04-07: the board issues to every active member a due that the assembly approved. */
export function ExtraordinaryDuePage() {
  const { contributionsApi } = useContributionsApis();
  const [form, setForm] = useState<Form>(EMPTY_FORM);
  const [errors, setErrors] = useState<Errors>({});
  const [confirming, setConfirming] = useState<ExtraordinaryDueInput>();
  const [pending, setPending] = useState(false);
  const [result, setResult] = useState<ExtraordinaryDueResult>();
  const [failure, setFailure] = useState<string>();

  const field = (name: keyof Form) => ({
    value: form[name],
    errorText: errors[name],
    onChange: (event: { target: { value: string } }) =>
      setForm((current) => ({ ...current, [name]: event.target.value })),
  });

  const review = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setResult(undefined);
    setFailure(undefined);
    const checked = validate(form);
    setErrors(checked.errors);
    setConfirming(checked.input);
  };

  const issue = async (input: ExtraordinaryDueInput) => {
    setPending(true);
    try {
      setResult(await contributionsApi.issueExtraordinaryDue(input));
      setForm(EMPTY_FORM);
    } catch (error) {
      setFailure(contributionsErrorMessage(error));
    } finally {
      setPending(false);
      setConfirming(undefined);
    }
  };

  return (
    <Box sx={{ maxWidth: 640 }}>
      <BackLink component={RouterLink} to="/dues/lookup">
        Volver a cuotas de socios
      </BackLink>
      <Box sx={{ mt: 2 }}>
        <PageTitle
          title="Cuota extraordinaria"
          description="Se emite una sola vez por acta a todos los socios activos."
        />
      </Box>
      <Stack spacing={2}>
        {result && <ResultNotice result={result} />}
        {failure && <NoticeBanner tone="error">{failure}</NoticeBanner>}
        <SurfaceCard>
          <Stack component="form" noValidate spacing={2} onSubmit={review}>
            <Box sx={{ display: "grid", gap: 2, gridTemplateColumns: { sm: "1fr 1fr" } }}>
              <FormField
                label="Monto por socio (USD)"
                autoComplete="off"
                inputProps={{ inputMode: "decimal" }}
                {...field("amount")}
              />
              <FormField label="Fecha de vencimiento" type="date" {...field("dueDate")} />
              <FormField
                label="Número de acta"
                autoComplete="off"
                inputProps={{ maxLength: 30 }}
                {...field("minutesNumber")}
                onChange={(event) =>
                  setForm((current) => ({
                    ...current,
                    minutesNumber: event.target.value.toUpperCase(),
                  }))
                }
              />
              <FormField label="Fecha del acta" type="date" {...field("minutesDate")} />
            </Box>
            <Button type="submit" variant="contained" sx={{ alignSelf: "flex-start" }}>
              Revisar emisión
            </Button>
          </Stack>
        </SurfaceCard>
      </Stack>
      <ConfirmDialog
        open={confirming !== undefined}
        title="Emitir a todos los socios activos"
        confirmLabel="Emitir cuota"
        pending={pending}
        onCancel={() => setConfirming(undefined)}
        onConfirm={() => {
          if (confirming) void issue(confirming);
        }}
      >
        {confirming && (
          <>
            <Typography variant="body2">
              Cada socio activo deberá {formatCents(confirming.amount)} hasta el{" "}
              {formatDay(confirming.dueDate)}, según el acta {confirming.minutesNumber} del{" "}
              {formatDay(confirming.minutesDate)}.
            </Typography>
            <Typography variant="body2">La emisión no se puede deshacer desde aquí.</Typography>
          </>
        )}
      </ConfirmDialog>
    </Box>
  );
}
