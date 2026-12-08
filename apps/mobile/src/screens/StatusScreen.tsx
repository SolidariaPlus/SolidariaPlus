import { ScrollView, StyleSheet, View } from "react-native";
import { AppText } from "../ui/AppText";
import { BrandLogo } from "../ui/BrandLogo";
import { Card } from "../ui/Card";
import { Icon, type IconName } from "../ui/Icon";
import { colors, space } from "../ui/theme";
import type { NoticeTone } from "../ui/Notice";
import { Button } from "../ui/Button";

export const PRIVACY_NOTICE =
  "Tus datos personales se tratan conforme a la Ley Orgánica de Protección de Datos Personales del Ecuador.";

const TONES: Readonly<Record<NoticeTone, { icon: IconName; color: string }>> = {
  info: { icon: "shield-lock-outline", color: colors.primary },
  success: { icon: "check-circle-outline", color: colors.success },
  warning: { icon: "alert-outline", color: colors.warning },
  error: { icon: "alert-circle-outline", color: colors.danger },
};

export interface StatusScreenProps {
  readonly tone: NoticeTone;
  readonly title: string;
  readonly description: string;
  readonly actionLabel: string;
  readonly onAction: () => void;
  readonly hint?: { readonly title: string; readonly items: readonly string[] };
}

/** One message and one main action; the action stays within reach of the thumb. */
export function StatusScreen(props: StatusScreenProps) {
  const { icon, color } = TONES[props.tone];
  return (
    <View style={styles.screen}>
      <ScrollView contentContainerStyle={styles.content}>
        <BrandLogo />
        <Icon name={icon} color={color} size={56} />
        <AppText variant="display">{props.title}</AppText>
        <AppText>{props.description}</AppText>
        {props.hint && (
          <Card>
            <AppText variant="title">{props.hint.title}</AppText>
            {props.hint.items.map((item) => (
              <AppText key={item} variant="label">
                • {item}
              </AppText>
            ))}
          </Card>
        )}
      </ScrollView>
      <View style={styles.footer}>
        <Button label={props.actionLabel} onPress={props.onAction} />
        <AppText variant="caption" style={styles.privacy}>
          {PRIVACY_NOTICE}
        </AppText>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1 },
  content: { flexGrow: 1, justifyContent: "center", padding: space.lg, gap: space.md },
  footer: { paddingHorizontal: space.lg, paddingBottom: space.md, gap: space.md },
  privacy: { textAlign: "center" },
});
