import { operationLabel, paysOut, type Receipt } from "@solidariaplus/teller-api";
import { Pressable, StyleSheet, View } from "react-native";
import { formatDate } from "../member/format";
import { AppText } from "../ui/AppText";
import { Icon } from "../ui/Icon";
import { colors, fonts, space, TOUCH_TARGET } from "../ui/theme";
import { useReceiptAmount } from "./receiptAmount";

/** Icon, sign and label tell the direction; colour only reinforces it. */
export function ReceiptRow({
  receipt,
  onPress,
}: {
  readonly receipt: Receipt;
  readonly onPress: () => void;
}) {
  const value = useReceiptAmount()(receipt);
  const out = paysOut(receipt);
  const label = operationLabel(receipt);
  const date = formatDate(receipt.recordedAt);

  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={`${label}, ${value.spoken}, ${date}`}
      accessibilityHint="Ver comprobante"
      onPress={onPress}
      android_ripple={{ color: colors.infoBorder }}
      style={styles.row}
    >
      <View style={[styles.badge, out ? styles.out : styles.in]}>
        <Icon
          name={out ? "arrow-top-right" : "arrow-bottom-left"}
          color={out ? colors.text : colors.success}
          size={20}
        />
      </View>
      <View style={styles.text}>
        <AppText style={styles.label}>{label}</AppText>
        <AppText variant="caption">
          {date}
          {receipt.folio && ` · ${receipt.folio}`}
        </AppText>
      </View>
      <AppText style={[styles.amount, !out && { color: colors.success }]}>{value.text}</AppText>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  row: {
    minHeight: TOUCH_TARGET,
    flexDirection: "row",
    alignItems: "center",
    gap: space.sm,
    paddingHorizontal: space.md,
    paddingVertical: space.sm,
    backgroundColor: colors.surface,
    borderBottomWidth: 1,
    borderBottomColor: colors.borderSubtle,
  },
  badge: {
    width: 40,
    height: 40,
    borderRadius: 20,
    alignItems: "center",
    justifyContent: "center",
  },
  out: { backgroundColor: colors.surfaceMuted },
  in: { backgroundColor: colors.successSurface },
  text: { flex: 1 },
  label: { fontFamily: fonts.bodyMedium },
  amount: { fontFamily: fonts.bodySemiBold, fontVariant: ["tabular-nums"] },
});
