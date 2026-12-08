import { StyleSheet, View } from "react-native";
import { AppText } from "./AppText";
import { Icon, type IconName } from "./Icon";
import { colors, radii, space } from "./theme";

export type NoticeTone = "info" | "success" | "warning" | "error";

const TONES: Readonly<
  Record<NoticeTone, { icon: IconName; color: string; surface: string; border: string }>
> = {
  info: {
    icon: "information-outline",
    color: colors.info,
    surface: colors.infoSurface,
    border: colors.infoBorder,
  },
  success: {
    icon: "check-circle-outline",
    color: colors.success,
    surface: colors.successSurface,
    border: colors.successSurface,
  },
  warning: {
    icon: "alert-outline",
    color: colors.warning,
    surface: colors.warningSurface,
    border: colors.warningBorder,
  },
  error: {
    icon: "alert-circle-outline",
    color: colors.danger,
    surface: colors.dangerSurface,
    border: colors.dangerBorder,
  },
};

export function Notice({
  tone,
  children,
}: {
  readonly tone: NoticeTone;
  readonly children: string;
}) {
  const { icon, color, surface, border } = TONES[tone];
  return (
    <View
      accessible
      accessibilityRole={tone === "error" ? "alert" : undefined}
      accessibilityLiveRegion="polite"
      style={[styles.notice, { backgroundColor: surface, borderColor: border }]}
    >
      <Icon name={icon} color={color} size={20} />
      <AppText variant="label" style={[styles.text, { color }]}>
        {children}
      </AppText>
    </View>
  );
}

const styles = StyleSheet.create({
  notice: {
    flexDirection: "row",
    gap: space.sm,
    padding: space.md,
    borderWidth: 1,
    borderRadius: radii.panel,
  },
  text: { flex: 1 },
});
