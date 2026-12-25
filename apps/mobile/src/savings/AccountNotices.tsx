import type { Member } from "@solidariaplus/member-api";
import { NOT_INSURED_NOTICE, savingsErrorMessage } from "@solidariaplus/savings-api";
import { StyleSheet, View } from "react-native";
import { RESTRICTION_LABELS } from "../member/labels";
import { AppText } from "../ui/AppText";
import { Button } from "../ui/Button";
import { Card } from "../ui/Card";
import { Icon } from "../ui/Icon";
import { Notice } from "../ui/Notice";
import { colors, space } from "../ui/theme";
import { isMissingAccount } from "./useAccount";

/** RF-03-06: says why the member cannot move money, before they go to the window. */
export function RestrictionNotice({ member }: { readonly member: Member | undefined }) {
  if (!member || member.eligibility.canTransact) return null;
  const reasons = member.eligibility.restrictions.map((code) => RESTRICTION_LABELS[code]);
  return (
    <Notice tone="warning">
      {`No se permiten movimientos en tu cuenta. ${
        reasons.length > 0
          ? `Motivo: ${reasons.join(", ").toLowerCase()}.`
          : "El registro de socios no autoriza transacciones."
      }`}
    </Notice>
  );
}

export function SavingsFailure({
  error,
  onRetry,
}: {
  readonly error: unknown;
  readonly onRetry: () => void;
}) {
  if (isMissingAccount(error)) {
    return (
      <Card>
        <AppText variant="title">Todavía no tienes una cuenta de ahorros</AppText>
        <AppText variant="label">
          Se abre sola, con saldo cero, cuando la Junta admite al socio. Si la admisión es reciente,
          espera unos segundos.
        </AppText>
        <Button label="Volver a consultar" variant="secondary" icon="refresh" onPress={onRetry} />
      </Card>
    );
  }
  return (
    <View style={styles.failure}>
      <Notice tone="error">{savingsErrorMessage(error)}</Notice>
      <Button label="Reintentar" variant="secondary" icon="refresh" onPress={onRetry} />
    </View>
  );
}

export function NotInsured() {
  return (
    <View style={styles.insured}>
      <Icon name="information-outline" color={colors.textMuted} size={18} />
      <AppText variant="caption" style={styles.insuredText}>
        {NOT_INSURED_NOTICE}
      </AppText>
    </View>
  );
}

const styles = StyleSheet.create({
  failure: { gap: space.sm },
  insured: { flexDirection: "row", gap: space.sm },
  insuredText: { flex: 1 },
});
