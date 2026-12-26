import { dueTitle, formatDay, isOverdue, type Due } from "@solidariaplus/contributions-api";
import { Pressable, StyleSheet, View } from "react-native";
import { useBalanceVisibility } from "../savings/BalanceVisibility";
import { AppText } from "../ui/AppText";
import { Icon } from "../ui/Icon";
import { colors, fonts, space, TOUCH_TARGET } from "../ui/theme";

export const dueDateLine = (due: Due) =>
  `${isOverdue(due) ? "Venció" : "Vence"} el ${formatDay(due.dueDate)}`;

/** Icon and wording say that a due is late; colour only reinforces it. */
export function DueRow({ due, onPress }: { readonly due: Due; readonly onPress: () => void }) {
  const { amount } = useBalanceVisibility();
  const late = isOverdue(due);
  const outstanding = amount(due.outstanding);
  const total = amount(due.amount);
  const partial = due.outstanding < due.amount;

  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={`${dueTitle(due)}, pendiente ${outstanding.spoken}, ${dueDateLine(due)}`}
      accessibilityHint="Ver detalle"
      onPress={onPress}
      android_ripple={{ color: colors.infoBorder }}
      style={styles.row}
    >
      <View style={[styles.badge, late ? styles.late : styles.pending]}>
        <Icon
          name={late ? "calendar-alert" : "calendar-clock"}
          color={late ? colors.warning : colors.info}
          size={20}
        />
      </View>
      <View style={styles.text}>
        <AppText style={styles.title}>{dueTitle(due)}</AppText>
        <AppText variant="caption" style={late && { color: colors.warning }}>
          {dueDateLine(due)}
        </AppText>
      </View>
      <View style={styles.amounts}>
        <AppText style={styles.amount}>{outstanding.text}</AppText>
        {partial && <AppText variant="caption">de {total.text}</AppText>}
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
  late: { backgroundColor: colors.warningSurface },
  pending: { backgroundColor: colors.infoSurface },
  text: { flex: 1 },
  title: { fontFamily: fonts.bodyMedium },
  amounts: { alignItems: "flex-end" },
  amount: { fontFamily: fonts.bodySemiBold, fontVariant: ["tabular-nums"] },
});
