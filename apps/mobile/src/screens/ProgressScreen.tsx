import { ActivityIndicator, StyleSheet, View } from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";
import { AppText } from "../ui/AppText";
import { BrandLogo } from "../ui/BrandLogo";
import { colors, space } from "../ui/theme";

export function ProgressScreen({ message }: { readonly message: string }) {
  const insets = useSafeAreaInsets();
  return (
    <View style={[styles.screen, { marginTop: insets.top, marginBottom: insets.bottom }]}>
      <BrandLogo size={56} />
      <ActivityIndicator size="large" color={colors.primary} />
      <AppText accessibilityLiveRegion="polite" variant="label" style={styles.message}>
        {message}
      </AppText>
    </View>
  );
}

const styles = StyleSheet.create({
  screen: {
    flex: 1,
    alignItems: "center",
    justifyContent: "center",
    gap: space.lg,
    padding: space.lg,
  },
  message: { textAlign: "center" },
});
