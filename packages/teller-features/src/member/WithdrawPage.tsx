import { Box, Button, LinearProgress, Stack, Typography } from "@mui/material";
import { PageTitle, useRemote } from "@solidariaplus/app-features";
import { formatCents } from "@solidariaplus/savings-api";
import {
  TellerApiError,
  tellerErrorMessage,
  WITHDRAWAL_CODE_SECONDS,
  type WithdrawalCode,
} from "@solidariaplus/teller-api";
import { NoticeBanner, SurfaceCard } from "@solidariaplus/ui";
import { colors, fontFamilies, radii } from "@solidariaplus/ui/tokens";
import { useCallback, useState, type ReactNode } from "react";
import { useTellerApis } from "../TellerContext";
import { useCountdown } from "./useCountdown";

const STEPS = [
  "Cuando estés frente al cajero, genera el código.",
  "Muéstrale los 6 dígitos y dile cuánto quieres retirar.",
  "El código sirve una vez y dura 2 minutos.",
];

export function WithdrawPage() {
  const { tellerApi } = useTellerApis();
  // The code lives only in this state: it is never cached or stored.
  const [code, setCode] = useState<WithdrawalCode>();
  const [error, setError] = useState<unknown>();
  const [pending, setPending] = useState(false);
  const secondsLeft = useCountdown(code?.expiresAt);

  const generate = () => {
    setPending(true);
    setError(undefined);
    tellerApi
      .issueWithdrawalCode()
      .then(setCode, setError)
      .finally(() => setPending(false));
  };

  const blocked = error instanceof TellerApiError && error.code === "RATE_LIMITED";
  const generateButton = (label: string) => (
    <Button variant="contained" onClick={generate} loading={pending}>
      {label}
    </Button>
  );

  let panel: ReactNode;
  if (blocked) {
    panel = (
      <NoticeBanner tone="warning" title="Retiros con código bloqueados">
        Hubo 3 intentos fallidos. Vuelve a probar en 15 minutos o habla con el cajero.
      </NoticeBanner>
    );
  } else if (!code) {
    panel = <AvailablePanel action={generateButton("Generar código de retiro")} />;
  } else if (secondsLeft === 0) {
    panel = (
      <SurfaceCard>
        <Stack spacing={1.5} sx={{ alignItems: "flex-start" }}>
          <Typography variant="h3" component="h2">
            El código venció
          </Typography>
          <Typography color="text.secondary">
            Ya no sirve. Genera otro cuando estés frente al cajero.
          </Typography>
          {generateButton("Generar otro código")}
        </Stack>
      </SurfaceCard>
    );
  } else {
    panel = (
      <ActiveCode code={code.code} secondsLeft={secondsLeft} onHide={() => setCode(undefined)} />
    );
  }

  return (
    <>
      <PageTitle title="Retirar dinero" description="Muestra un código en la ventanilla." />
      <Box
        sx={{
          display: "grid",
          gap: 3,
          alignItems: "start",
          gridTemplateColumns: { xs: "minmax(0, 1fr)", md: "minmax(0,1.3fr) minmax(0,1fr)" },
        }}
      >
        <Stack spacing={2}>
          {error !== undefined && !blocked && (
            <NoticeBanner tone="error">{tellerErrorMessage(error)}</NoticeBanner>
          )}
          <Box aria-live="polite">{panel}</Box>
        </Stack>
        <SurfaceCard>
          <Typography variant="h3" component="h2" sx={{ mb: 1.5 }}>
            {code ? "Protege tu código" : "Cómo funciona"}
          </Typography>
          {code ? (
            <Typography variant="body2" color="text.secondary">
              Solo muéstraselo al cajero que te atiende. Nadie de la asociación te lo pedirá por
              teléfono o mensaje.
            </Typography>
          ) : (
            <Box component="ol" sx={{ m: 0, pl: 2.5, display: "grid", gap: 1 }}>
              {STEPS.map((step) => (
                <Typography component="li" variant="body2" color="text.secondary" key={step}>
                  {step}
                </Typography>
              ))}
            </Box>
          )}
        </SurfaceCard>
      </Box>
    </>
  );
}

function AvailablePanel({ action }: { readonly action: ReactNode }) {
  const { savingsApi } = useTellerApis();
  const load = useCallback(() => savingsApi.getMyAccount(), [savingsApi]);
  // The balance is a courtesy here: without it the code can still be generated.
  const { data } = useRemote(load, "savings:account:me");

  return (
    <Box
      sx={{
        borderRadius: `${radii.card}px`,
        bgcolor: colors.navy,
        color: colors.onNavy,
        p: { xs: 2.5, sm: 4 },
        "& .MuiButton-contained": {
          bgcolor: colors.surface,
          color: colors.navy,
          "&:hover": { bgcolor: colors.onNavyMuted },
        },
      }}
    >
      <Stack spacing={2} sx={{ alignItems: "flex-start" }}>
        <Box>
          <Typography variant="body2" sx={{ color: colors.onNavyMuted }}>
            Disponible para retirar
          </Typography>
          <Typography
            component="p"
            variant="h1"
            sx={{ fontSize: { xs: 36, sm: 48 }, fontVariantNumeric: "tabular-nums" }}
          >
            {data ? formatCents(data.availableBalance, data.currencyCode) : "—"}
          </Typography>
        </Box>
        {action}
      </Stack>
    </Box>
  );
}

function ActiveCode({
  code,
  secondsLeft,
  onHide,
}: {
  readonly code: string;
  readonly secondsLeft: number;
  readonly onHide: () => void;
}) {
  const clock = `${Math.floor(secondsLeft / 60)}:${String(secondsLeft % 60).padStart(2, "0")}`;
  return (
    <SurfaceCard>
      <Stack spacing={2} sx={{ alignItems: "center", textAlign: "center" }}>
        <Typography variant="body2" color="text.secondary">
          Tu código de retiro
        </Typography>
        <Typography
          component="p"
          sx={{
            fontFamily: fontFamilies.mono,
            fontSize: { xs: 40, sm: 56 },
            fontWeight: 700,
            letterSpacing: "0.12em",
            color: colors.navy,
            whiteSpace: "nowrap",
          }}
        >
          {`${code.slice(0, 3)} ${code.slice(3)}`}
        </Typography>
        <LinearProgress
          variant="determinate"
          value={(secondsLeft / WITHDRAWAL_CODE_SECONDS) * 100}
          aria-label="Tiempo restante del código"
          sx={{ alignSelf: "stretch" }}
        />
        {/* Not announced every second. */}
        <Typography variant="body2" color="text.secondary" aria-live="off">
          Vence en {clock}
        </Typography>
        <Button variant="text" onClick={onHide}>
          Ocultar código
        </Button>
      </Stack>
    </SurfaceCard>
  );
}
