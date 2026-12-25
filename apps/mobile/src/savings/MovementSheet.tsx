import { MOVEMENT_TYPE_LABELS, type StatementRow } from "@solidariaplus/savings-api";
import { StyleSheet, View } from "react-native";
import { formatDateTime } from "../member/format";
import { AppText } from "../ui/AppText";
import { BottomSheet } from "../ui/BottomSheet";
import { Button } from "../ui/Button";
import { colors, fonts, space } from "../ui/theme";
import { NotInsured } from "./AccountNotices";
import { useBalanceVisibility } from "./BalanceVisibility";
import { MOVEMENT_STYLES } from "./MovementRow";

function Detail({ label, value, spoken }: { label: string; value: string; spoken?: string }) {
  return (
    <View accessible accessibilityLabel={`${label}: ${spoken ?? value}`} style={styles.detail}>
      <AppText variant="label">{label}</AppText>
      <AppText selectable>{value}</AppText>
    </View>
  );
}

/** Everything MS-03 knows about one movement. */
export function MovementSheet({
  row,
  currencyCode,
  onClose,
}: {
  readonly row: StatementRow | undefined;
  readonly currencyCode: string;
  readonly onClose: () => void;
}) {
  const { amount, signed } = useBalanceVisibility();
  if (!row) return null;
  const { movement, balance } = row;
  const value = signed(movement.amount, currencyCode);
  const after = amount(balance, currencyCode);

  return (
    <BottomSheet visible onClose={onClose}>
      <AppText variant="title">{MOVEMENT_TYPE_LABELS[movement.type]}</AppText>
      <AppText
        accessibilityLabel={`Monto: ${value.spoken}`}
        style={[styles.amount, { color: MOVEMENT_STYLES[movement.type].color }]}
      >
        {value.text}
      </AppText>
      <Detail label="Fecha y hora" value={formatDateTime(movement.recordedAt)} />
      <Detail label="Saldo después del movimiento" value={after.text} spoken={after.spoken} />
      {movement.descriptionCode && <Detail label="Referencia" value={movement.descriptionCode} />}
      <Detail label="Identificador" value={movement.movementId} />
      <NotInsured />
      <Button label="Entendido" variant="secondary" onPress={onClose} />
    </BottomSheet>
  );
}

const styles = StyleSheet.create({
  amount: {
    fontFamily: fonts.headingBold,
    fontSize: 32,
    lineHeight: 40,
    color: colors.text,
    fontVariant: ["tabular-nums"],
  },
  detail: { gap: space.xs / 2 },
});
