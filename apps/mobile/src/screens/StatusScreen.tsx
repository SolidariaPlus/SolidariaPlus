import { ScrollView, StyleSheet, View } from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";
import { AppText } from "../ui/AppText";
import { BrandLogo } from "../ui/BrandLogo";
import { Card } from "../ui/Card";
import { Icon, type IconName } from "../ui/Icon";
import { colors, space } from "../ui/theme";
import type { NoticeTone } from "../ui/Notice";
import { Button } from "../ui/Button";

export const PRIVACY_NOTICE =
  "Tus datos personales se tratan conforme a la Ley Orgánica de Protección de Datos Personales del Ecuador.";

const TONES: Readonly<Record<NoticeTone, { icon: IconName; color: string; surface: string }>> = {
  info: { icon: "shield-lock-outline", color: colors.primary, surface: colors.infoSurface },
  success: { icon: "check-circle-outline", color: colors.success, surface: colors.successSurface },
  warning: { icon: "alert-outline", color: colors.warning, surface: colors.warningSurface },
  error: { icon: "alert-circle-outline", color: colors.danger, surface: colors.dangerSurface },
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
  const { icon, color, surface } = TONES[props.tone];
  const insets = useSafeAreaInsets();
  return (
    <View style={[styles.screen, { paddingTop: insets.top, paddingBottom: insets.bottom }]}>
      <ScrollView contentContainerStyle={styles.content}>
        <BrandLogo size={48} />
        <View style={[styles.badge, { backgroundColor: surface }]}>
          <Icon name={icon} color={color} size={32} />
        </View>
        <AppText variant="display">{props.title}</AppText>
        <AppText>{props.description}</AppText>
        {props.hint && (
          <Card>
            <AppText variant="title">{props.hint.title}</AppText>
            {props.hint.items.map((item) => (
              <View key={item} style={styles.item}>
                <Icon name="chevron-right" color={colors.primary} size={20} />
                <AppText variant="label" style={styles.itemText}>
                  {item}
                </AppText>
              </View>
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
  badge: {
    width: 64,
    height: 64,
    borderRadius: 32,
    alignItems: "center",
    justifyContent: "center",
    marginTop: space.lg,
  },
  item: { flexDirection: "row", gap: space.xs },
  itemText: { flex: 1 },
});
