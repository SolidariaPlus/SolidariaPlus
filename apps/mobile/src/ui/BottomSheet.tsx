import type { ReactNode } from "react";
import { Modal, Pressable, ScrollView, StyleSheet, View } from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";
import { colors, CONTENT_WIDTH, radii, space } from "./theme";

/** Modal sheet that the back button and a tap outside both close. */
export function BottomSheet({
  visible,
  onClose,
  children,
}: {
  readonly visible: boolean;
  readonly onClose: () => void;
  readonly children: ReactNode;
}) {
  const insets = useSafeAreaInsets();
  return (
    <Modal transparent visible={visible} animationType="slide" onRequestClose={onClose}>
      <View style={styles.backdrop}>
        <Pressable accessibilityLabel="Cerrar" style={styles.scrim} onPress={onClose} />
        <View style={[styles.sheet, { paddingBottom: insets.bottom + space.md }]}>
          <ScrollView contentContainerStyle={styles.content}>{children}</ScrollView>
        </View>
      </View>
    </Modal>
  );
}

const styles = StyleSheet.create({
  backdrop: { flex: 1, justifyContent: "flex-end" },
  scrim: { ...StyleSheet.absoluteFill, backgroundColor: "rgba(15, 23, 42, 0.5)" },
  sheet: {
    width: "100%",
    maxWidth: CONTENT_WIDTH,
    alignSelf: "center",
    maxHeight: "90%",
    backgroundColor: colors.surface,
    borderTopLeftRadius: radii.card,
    borderTopRightRadius: radii.card,
  },
  content: { padding: space.lg, gap: space.md },
});
