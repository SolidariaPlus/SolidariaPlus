import { StyleSheet, View } from "react-native";
import { Card } from "./Card";
import { colors, radii } from "./theme";

/** Placeholder with the shape of a card, so the content does not jump when it arrives. */
export function Skeleton({
  label,
  lines = 4,
}: {
  readonly label: string;
  readonly lines?: number;
}) {
  return (
    <View accessible accessibilityLabel={label} accessibilityState={{ busy: true }}>
      <Card>
        {Array.from({ length: lines }, (_, index) => (
          <View key={index} style={[styles.bar, { width: index % 2 === 0 ? "60%" : "90%" }]} />
        ))}
      </Card>
    </View>
  );
}

const styles = StyleSheet.create({
  bar: { height: 16, borderRadius: radii.control, backgroundColor: colors.surfaceMuted },
});
