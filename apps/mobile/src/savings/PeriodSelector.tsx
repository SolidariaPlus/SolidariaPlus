import DateTimePicker from "@react-native-community/datetimepicker";
import { businessDate, presetPeriods, type StatementPeriod } from "@solidariaplus/savings-api";
import { useState } from "react";
import { Pressable, StyleSheet, View } from "react-native";
import { formatBusinessDate } from "../member/labels";
import { AppText } from "../ui/AppText";
import { Icon } from "../ui/Icon";
import { colors, fonts, radii, space, TOUCH_TARGET } from "../ui/theme";

export interface SelectedPeriod extends StatementPeriod {
  readonly custom: boolean;
}

/** The picker works with local dates: noon keeps the day whatever the offset. */
function toDate(day: string): Date {
  const [year = 0, month = 1, date = 1] = day.split("-").map(Number);
  return new Date(year, month - 1, date, 12);
}

function toDay(date: Date): string {
  const two = (value: number) => String(value).padStart(2, "0");
  return `${date.getFullYear()}-${two(date.getMonth() + 1)}-${two(date.getDate())}`;
}

function Chip({
  label,
  selected,
  onPress,
}: {
  readonly label: string;
  readonly selected: boolean;
  readonly onPress: () => void;
}) {
  return (
    <View style={styles.chipClip}>
      <Pressable
        accessibilityRole="button"
        accessibilityState={{ selected }}
        onPress={onPress}
        android_ripple={{ color: colors.infoBorder }}
        style={[styles.chip, selected && styles.chipSelected]}
      >
        {selected && <Icon name="check" color={colors.info} size={18} />}
        <AppText variant="label" style={selected ? styles.chipTextSelected : styles.chipText}>
          {label}
        </AppText>
      </Pressable>
    </View>
  );
}

export function PeriodSelector({
  period,
  onChange,
}: {
  readonly period: SelectedPeriod;
  readonly onChange: (next: SelectedPeriod) => void;
}) {
  const [picking, setPicking] = useState<"from" | "to">();
  const today = businessDate(new Date());

  const pick = (date: Date) => {
    const field = picking;
    setPicking(undefined);
    if (field) onChange({ ...period, custom: true, [field]: toDay(date) });
  };

  return (
    <View style={styles.selector}>
      <View style={styles.chips}>
        {presetPeriods(today).map(({ label, from, to }) => (
          <Chip
            key={label}
            label={label}
            selected={!period.custom && period.from === from && period.to === to}
            onPress={() => onChange({ custom: false, from, to })}
          />
        ))}
        <Chip
          label="Personalizado"
          selected={period.custom}
          onPress={() => onChange({ ...period, custom: true })}
        />
      </View>
      {period.custom && (
        <View style={styles.range}>
          {(["from", "to"] as const).map((field) => {
            const name = field === "from" ? "Desde" : "Hasta";
            const day = formatBusinessDate(period[field]);
            return (
              <Pressable
                key={field}
                accessibilityRole="button"
                accessibilityLabel={`${name} ${day}. Cambiar fecha`}
                onPress={() => setPicking(field)}
                android_ripple={{ color: colors.infoBorder }}
                style={styles.date}
              >
                <AppText variant="caption">{name}</AppText>
                <AppText>{day}</AppText>
              </Pressable>
            );
          })}
        </View>
      )}
      {picking && (
        <DateTimePicker
          testID="date-picker"
          mode="date"
          value={toDate(period[picking])}
          // Each end limits the other, so an impossible period cannot be chosen.
          minimumDate={picking === "to" ? toDate(period.from) : undefined}
          maximumDate={toDate(picking === "from" ? period.to : today)}
          onValueChange={(_event, date) => pick(date)}
          onDismiss={() => setPicking(undefined)}
        />
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  selector: { gap: space.sm },
  chips: { flexDirection: "row", flexWrap: "wrap", gap: space.sm },
  chipClip: { borderRadius: radii.control, overflow: "hidden" },
  chip: {
    minHeight: TOUCH_TARGET,
    flexDirection: "row",
    alignItems: "center",
    gap: space.xs,
    paddingHorizontal: space.md,
    borderWidth: 1,
    borderColor: colors.border,
    borderRadius: radii.control,
    backgroundColor: colors.surface,
  },
  chipSelected: { backgroundColor: colors.infoSurface, borderColor: colors.info },
  chipText: { color: colors.text },
  chipTextSelected: { color: colors.info, fontFamily: fonts.bodySemiBold },
  range: { flexDirection: "row", gap: space.sm },
  date: {
    flex: 1,
    minHeight: TOUCH_TARGET,
    paddingHorizontal: space.md,
    paddingVertical: space.xs,
    borderWidth: 1,
    borderColor: colors.border,
    borderRadius: radii.control,
    backgroundColor: colors.surface,
  },
});
