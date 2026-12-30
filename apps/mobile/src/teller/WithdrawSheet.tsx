import {
  TellerApiError,
  tellerErrorMessage,
  WITHDRAWAL_CODE_SECONDS,
  type WithdrawalCode,
} from "@solidariaplus/teller-api";
import { useState } from "react";
import { StyleSheet, View } from "react-native";
import { AppText } from "../ui/AppText";
import { BottomSheet } from "../ui/BottomSheet";
import { Button } from "../ui/Button";
import { Notice } from "../ui/Notice";
import { colors, fonts, space } from "../ui/theme";
import { useTellerApi } from "./TellerApiContext";
import { useCountdown } from "./useCountdown";

const HOW_IT_WORKS =
  "Cuando estés frente al cajero, genera el código y muéstraselo. Sirve una vez y dura 2 minutos.";

function ActiveCode({
  code: { code, expiresAt },
  onHide,
  onRenew,
  renewing,
}: {
  readonly code: WithdrawalCode;
  readonly onHide: () => void;
  readonly onRenew: () => void;
  readonly renewing: boolean;
}) {
  const left = useCountdown(expiresAt);
  if (left === 0) {
    return (
      <>
        <AppText variant="title" accessibilityLiveRegion="polite">
          El código venció
        </AppText>
        <AppText variant="label">Ya no sirve. Genera otro cuando estés frente al cajero.</AppText>
        <Button label="Generar otro código" onPress={onRenew} loading={renewing} />
      </>
    );
  }
  const clock = `${Math.floor(left / 60)}:${String(left % 60).padStart(2, "0")}`;
  return (
    <View style={styles.active}>
      <AppText variant="label">Tu código de retiro</AppText>
      <AppText
        // Read digit by digit, not as one large number.
        accessibilityLabel={`Tu código de retiro: ${code.split("").join(" ")}`}
        adjustsFontSizeToFit
        numberOfLines={1}
        style={styles.code}
      >
        {`${code.slice(0, 3)} ${code.slice(3)}`}
      </AppText>
      <View
        accessibilityRole="progressbar"
        accessibilityLabel="Tiempo restante del código"
        accessibilityValue={{ min: 0, max: WITHDRAWAL_CODE_SECONDS, now: left }}
        style={styles.track}
      >
        <View style={[styles.fill, { width: `${(left / WITHDRAWAL_CODE_SECONDS) * 100}%` }]} />
      </View>
      <AppText variant="label">{`Vence en ${clock}`}</AppText>
      <AppText variant="caption" style={styles.centered}>
        Solo muéstraselo al cajero que te atiende. Nadie de la asociación te lo pedirá por teléfono
        o mensaje.
      </AppText>
      <Button label="Ocultar código" variant="secondary" onPress={onHide} />
    </View>
  );
}

/** The code lives only in this sheet: closing it forgets the code, and nothing stores it. */
export function WithdrawSheet({ onClose }: { readonly onClose: () => void }) {
  const api = useTellerApi();
  const [code, setCode] = useState<WithdrawalCode>();
  const [error, setError] = useState<unknown>();
  const [pending, setPending] = useState(false);

  const generate = () => {
    setPending(true);
    setError(undefined);
    api
      .issueWithdrawalCode()
      .then(setCode, setError)
      .finally(() => setPending(false));
  };

  const blocked = error instanceof TellerApiError && error.code === "RATE_LIMITED";

  return (
    <BottomSheet visible onClose={onClose}>
      {blocked ? (
        <Notice tone="warning">
          Retiros con código bloqueados: hubo 3 intentos fallidos. Vuelve a probar en 15 minutos o
          habla con el cajero.
        </Notice>
      ) : (
        <>
          {error !== undefined && <Notice tone="error">{tellerErrorMessage(error)}</Notice>}
          {code ? (
            <ActiveCode
              key={code.expiresAt.getTime()}
              code={code}
              renewing={pending}
              onRenew={generate}
              onHide={() => setCode(undefined)}
            />
          ) : (
            <>
              <AppText variant="title">Retirar dinero</AppText>
              <AppText variant="label">{HOW_IT_WORKS}</AppText>
              <Button label="Generar código de retiro" onPress={generate} loading={pending} />
            </>
          )}
        </>
      )}
      <Button label="Cerrar" variant="secondary" onPress={onClose} />
    </BottomSheet>
  );
}

const styles = StyleSheet.create({
  active: { alignItems: "center", gap: space.md },
  code: {
    fontFamily: fonts.headingBold,
    fontSize: 48,
    lineHeight: 60,
    letterSpacing: 4,
    color: colors.navy,
    fontVariant: ["tabular-nums"],
  },
  track: {
    alignSelf: "stretch",
    height: 8,
    borderRadius: 4,
    overflow: "hidden",
    backgroundColor: colors.surfaceMuted,
  },
  fill: { height: "100%", backgroundColor: colors.primary },
  centered: { textAlign: "center" },
});
