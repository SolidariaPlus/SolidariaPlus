import { ActivityIndicator, Pressable, StyleSheet, View } from "react-native";
import { AppText } from "./AppText";
import { Icon, type IconName } from "./Icon";
import { colors, fonts, radii, space, TOUCH_TARGET } from "./theme";

export interface ButtonProps {
  readonly label: string;
  readonly onPress: () => void;
  readonly variant?: "primary" | "secondary";
  readonly icon?: IconName;
  readonly loading?: boolean;
}

export function Button({ label, onPress, variant = "primary", icon, loading }: ButtonProps) {
  const primary = variant === "primary";
  const color = primary ? colors.onPrimary : colors.link;
  return (
    <View style={styles.clip}>
      <Pressable
        accessibilityRole="button"
        accessibilityLabel={label}
        accessibilityState={{ disabled: loading, busy: loading }}
        disabled={loading}
        onPress={onPress}
        android_ripple={{ color: primary ? colors.primaryActive : colors.infoBorder }}
        style={[styles.button, primary ? styles.primary : styles.secondary]}
      >
        {loading ? (
          <ActivityIndicator color={color} />
        ) : (
          icon && <Icon name={icon} color={color} size={20} />
        )}
        <AppText style={[styles.label, { color }]}>{label}</AppText>
      </Pressable>
    </View>
  );
}

const styles = StyleSheet.create({
  // Keeps the ripple inside the rounded corners.
  clip: { borderRadius: radii.panel, overflow: "hidden" },
  button: {
    minHeight: TOUCH_TARGET,
    paddingHorizontal: space.md,
    paddingVertical: space.sm,
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "center",
    gap: space.sm,
    borderWidth: 1,
    borderRadius: radii.panel,
  },
  primary: { backgroundColor: colors.primary, borderColor: colors.primary },
  secondary: { backgroundColor: colors.surface, borderColor: colors.border },
  label: { fontFamily: fonts.bodySemiBold, textAlign: "center", flexShrink: 1 },
});
