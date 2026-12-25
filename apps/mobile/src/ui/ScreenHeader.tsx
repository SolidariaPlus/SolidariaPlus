import type { ReactNode } from "react";
import { StyleSheet, View } from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";
import { AppText } from "./AppText";
import { colors, space, TOUCH_TARGET } from "./theme";

/** Top app bar of a tab: a title, or the brand on the first one. */
export function ScreenHeader({
  title,
  children,
}: {
  readonly title?: string;
  readonly children?: ReactNode;
}) {
  const insets = useSafeAreaInsets();
  return (
    <View style={[styles.header, { paddingTop: insets.top + space.sm }]}>
      {title ? <AppText variant="title">{title}</AppText> : children}
    </View>
  );
}

const styles = StyleSheet.create({
  header: {
    minHeight: TOUCH_TARGET + space.sm,
    justifyContent: "center",
    paddingHorizontal: space.md,
    paddingBottom: space.sm,
    backgroundColor: colors.surface,
    borderBottomWidth: 1,
    borderBottomColor: colors.borderSubtle,
  },
});
