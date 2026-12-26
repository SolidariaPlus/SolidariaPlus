import { dueTitle, formatDay, type Due } from "@solidariaplus/contributions-api";
import { StyleSheet, View } from "react-native";
import { useBalanceVisibility, type Amount } from "../savings/BalanceVisibility";
import { AppText } from "../ui/AppText";
import { BottomSheet } from "../ui/BottomSheet";
import { Button } from "../ui/Button";
import { space } from "../ui/theme";
import { dueDateLine } from "./DueRow";

function Detail({ label, value }: { readonly label: string; readonly value: string | Amount }) {
  const { text, spoken } = typeof value === "string" ? { text: value, spoken: value } : value;
  return (
    <View accessible accessibilityLabel={`${label}: ${spoken}`} style={styles.detail}>
      <AppText variant="label">{label}</AppText>
      <AppText selectable>{text}</AppText>
    </View>
  );
}

export function DueSheet({
  due,
  onClose,
}: {
  readonly due: Due | undefined;
  readonly onClose: () => void;
}) {
  const { amount } = useBalanceVisibility();
  if (!due) return null;

  return (
    <BottomSheet visible onClose={onClose}>
      <AppText variant="title">{dueTitle(due)}</AppText>
      <AppText variant="label">{dueDateLine(due)}. Se paga en la ventanilla de tu caja.</AppText>
      <Detail label="Pendiente de pago" value={amount(due.outstanding)} />
      <Detail label="Monto de la cuota" value={amount(due.amount)} />
      <Detail label="Ya pagado" value={amount(due.amount - due.outstanding)} />
      {due.minutesNumber && <Detail label="Acta de asamblea" value={due.minutesNumber} />}
      {due.minutesDate && <Detail label="Fecha del acta" value={formatDay(due.minutesDate)} />}
      <Button label="Entendido" variant="secondary" onPress={onClose} />
    </BottomSheet>
  );
}

const styles = StyleSheet.create({ detail: { gap: space.xs / 2 } });
