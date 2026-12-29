import { Box, Button, Stack, Typography } from "@mui/material";
import { parseAmountToCents } from "@solidariaplus/contributions-api";
import { formatCents } from "@solidariaplus/savings-api";
import type { OpenSession } from "@solidariaplus/teller-api";
import { FormField, NoticeBanner, SurfaceCard } from "@solidariaplus/ui";
import { useState } from "react";
import type { OperationFormProps } from "./CollectionForm";

export function WithdrawalForm({
  memberId,
  tabs,
  onReview,
  session,
  rejection,
}: OperationFormProps & {
  readonly session: OpenSession;
  /** The last rejected send: its code cannot be used again. */
  readonly rejection: unknown;
}) {
  const [amount, setAmount] = useState("");
  const [code, setCode] = useState("");
  const [attesting, setAttesting] = useState(false);
  const [statement, setStatement] = useState("");
  const [seen, setSeen] = useState(rejection);
  if (rejection !== seen) {
    setSeen(rejection);
    if (rejection) setCode("");
  }

  const cents = parseAmountToCents(amount);
  const problem =
    cents === undefined
      ? undefined
      : cents > session.singleOperationLimit
        ? "Supera el máximo por operación."
        : cents > session.cashOnHand
          ? "No hay efectivo suficiente en la caja."
          : undefined;
  const authorization = attesting
    ? statement.trim() && { attestation: statement.trim() }
    : code.length === 6 && { withdrawalCode: code };
  const ready = cents !== undefined && !problem && Boolean(authorization);

  const submit = () => {
    if (!ready || !authorization) return;
    onReview({ kind: "withdrawal", input: { memberId, amount: cents, ...authorization } });
  };

  return (
    <>
      <Box sx={{ gridColumn: { md: 1 } }}>
        <SurfaceCard>
          <Stack
            component="form"
            id="withdrawal"
            noValidate
            spacing={2}
            onSubmit={(event) => {
              event.preventDefault();
              submit();
            }}
          >
            {tabs}
            <FormField
              label="Valor a entregar"
              value={amount}
              autoComplete="off"
              errorText={problem}
              helperText={`Máximo por operación: ${formatCents(session.singleOperationLimit)}.`}
              onChange={(event) => setAmount(event.target.value)}
              inputProps={{ inputMode: "decimal" }}
            />
            {attesting ? (
              <FormField
                label="Declaración del cajero"
                value={statement}
                multiline
                minRows={3}
                helperText="Cómo verificaste que quien retira es el socio."
                onChange={(event) => setStatement(event.target.value)}
              />
            ) : (
              <FormField
                label="Código de retiro de la app del socio"
                value={code}
                autoComplete="one-time-code"
                helperText="Dura 2 minutos. Tras 3 intentos fallidos se bloquea 15 minutos."
                onChange={(event) => setCode(event.target.value.replace(/\D/g, "").slice(0, 6))}
                inputProps={{ inputMode: "numeric" }}
              />
            )}
            <Button
              variant="text"
              onClick={() => setAttesting(!attesting)}
              sx={{ alignSelf: "flex-start", textAlign: "left" }}
            >
              {attesting
                ? "Usar el código del socio"
                : "El socio no tiene la app: registrar una declaración"}
            </Button>
          </Stack>
        </SurfaceCard>
      </Box>
      <Box sx={{ gridColumn: { md: 2 }, gridRow: { md: "1 / span 2" } }}>
        <SurfaceCard>
          <Stack spacing={2}>
            <Box aria-live="polite">
              <Typography variant="body2" color="text.secondary">
                Total a entregar
              </Typography>
              <Typography
                component="p"
                variant="h1"
                sx={{ fontSize: 40, fontVariantNumeric: "tabular-nums" }}
              >
                {formatCents(cents ?? 0)}
              </Typography>
            </Box>
            <NoticeBanner tone="neutral">
              Entrega el efectivo solo cuando veas el comprobante.
            </NoticeBanner>
            <Button type="submit" form="withdrawal" variant="contained" disabled={!ready}>
              Revisar y entregar
            </Button>
          </Stack>
        </SurfaceCard>
      </Box>
    </>
  );
}
