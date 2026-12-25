import {
  MOVEMENT_TYPE_LABELS,
  type MovementType,
  type StatementRow,
} from "@solidariaplus/savings-api";
import { Pressable, StyleSheet, View } from "react-native";
import { formatDate, formatDateTime, formatTime } from "../member/format";
import { AppText } from "../ui/AppText";
import { Icon, type IconName } from "../ui/Icon";
import { colors, fonts, space, TOUCH_TARGET } from "../ui/theme";
import { useBalanceVisibility } from "./BalanceVisibility";

/** Icon, sign and label tell the direction; colour only reinforces it. */
export const MOVEMENT_STYLES: Readonly<
  Record<MovementType, { icon: IconName; color: string; surface: string }>
> = {
  CREDIT: { icon: "arrow-bottom-left", color: colors.success, surface: colors.successSurface },
  DEBIT: { icon: "arrow-top-right", color: colors.text, surface: colors.surfaceMuted },
  INTEREST: { icon: "percent-outline", color: colors.success, surface: colors.successSurface },
};

export function MovementRow({
  row: { movement, balance },
  currencyCode,
  onPress,
  withDate = false,
}: {
  readonly row: StatementRow;
  readonly currencyCode: string;
  readonly onPress: () => void;
  /** Rows outside a day group say their date. */
  readonly withDate?: boolean;
}) {
  const { amount, signed } = useBalanceVisibility();
  const { icon, color, surface } = MOVEMENT_STYLES[movement.type];
  const label = MOVEMENT_TYPE_LABELS[movement.type];
  const value = signed(movement.amount, currencyCode);
  const after = amount(balance, currencyCode);

  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={`${label}, ${value.spoken}, ${formatDateTime(movement.recordedAt)}`}
      accessibilityHint="Ver detalle"
      onPress={onPress}
      android_ripple={{ color: colors.infoBorder }}
      style={styles.row}
    >
      <View style={[styles.badge, { backgroundColor: surface }]}>
        <Icon name={icon} color={color} size={20} />
      </View>
      <View style={styles.text}>
        <AppText style={styles.label}>{label}</AppText>
        <AppText variant="caption">
          {withDate ? formatDate(movement.recordedAt) : formatTime(movement.recordedAt)}
        </AppText>
      </View>
      <View style={styles.amounts}>
        <AppText style={[styles.amount, { color }]}>{value.text}</AppText>
        <AppText variant="caption" style={styles.after}>
          Saldo {after.text}
        </AppText>
      </View>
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
  },
  badge: {
    width: 40,
    height: 40,
    borderRadius: 20,
    alignItems: "center",
    justifyContent: "center",
  },
  text: { flex: 1 },
  label: { fontFamily: fonts.bodyMedium },
  amounts: { alignItems: "flex-end" },
  amount: { fontFamily: fonts.bodySemiBold, fontVariant: ["tabular-nums"] },
  after: { fontVariant: ["tabular-nums"] },
});
