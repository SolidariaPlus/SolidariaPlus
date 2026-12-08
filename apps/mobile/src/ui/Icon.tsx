import MaterialCommunityIcons from "@expo/vector-icons/MaterialCommunityIcons";
import type { ComponentProps } from "react";
import { View } from "react-native";

export type IconName = ComponentProps<typeof MaterialCommunityIcons>["name"];

/** Decorative: the meaning is always carried by the text next to it. */
export function Icon({
  name,
  color,
  size = 24,
}: {
  readonly name: IconName;
  readonly color: string;
  readonly size?: number;
}) {
  return (
    <View accessibilityElementsHidden importantForAccessibility="no-hide-descendants">
      <MaterialCommunityIcons name={name} size={size} color={color} />
    </View>
  );
}
