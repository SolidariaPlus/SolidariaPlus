import type { ReactNode } from "react";
import { StyleSheet, View } from "react-native";
import { colors, radii, space } from "./theme";

export function Card({ children }: { readonly children: ReactNode }) {
  return <View style={styles.card}>{children}</View>;
}

const styles = StyleSheet.create({
  card: {
    backgroundColor: colors.surface,
    borderColor: colors.borderSubtle,
    borderWidth: 1,
    borderRadius: radii.card,
    padding: space.md,
    gap: space.md,
    elevation: 1,
  },
});
