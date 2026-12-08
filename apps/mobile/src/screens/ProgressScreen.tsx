import { ActivityIndicator, StyleSheet, View } from "react-native";
import { AppText } from "../ui/AppText";
import { BrandLogo } from "../ui/BrandLogo";
import { colors, space } from "../ui/theme";

export function ProgressScreen({ message }: { readonly message: string }) {
  return (
    <View style={styles.screen}>
      <BrandLogo />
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
