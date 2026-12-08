import { Text, type TextProps } from "react-native";
import { typography } from "./theme";

export type TextVariant = keyof typeof typography;

export function AppText({
  variant = "body",
  style,
  ...props
}: TextProps & { readonly variant?: TextVariant }) {
  const heading = variant === "display" || variant === "title";
  return (
    <Text
      accessibilityRole={heading ? "header" : undefined}
      {...props}
      style={[typography[variant], style]}
    />
  );
}
