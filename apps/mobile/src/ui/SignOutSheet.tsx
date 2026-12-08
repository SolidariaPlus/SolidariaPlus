import { useState } from "react";
import { Modal, Pressable, ScrollView, StyleSheet, Switch, View } from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";
import { useAuth } from "../auth/AuthContext";
import { AppText } from "./AppText";
import { Button } from "./Button";
import { Notice } from "./Notice";
import { colors, radii, space, TOUCH_TARGET } from "./theme";

export function SignOutSheet({
  visible,
  onClose,
}: {
  readonly visible: boolean;
  readonly onClose: () => void;
}) {
  const { signOut } = useAuth();
  const insets = useSafeAreaInsets();
  const [everywhere, setEverywhere] = useState(false);
  const [pending, setPending] = useState(false);
  const [failed, setFailed] = useState(false);

  const confirm = () => {
    setPending(true);
    setFailed(false);
    signOut(everywhere ? "all" : "current")
      .catch(() => setFailed(true))
      .finally(() => setPending(false));
  };

  const cancel = () => {
    if (pending) return;
    setFailed(false);
    onClose();
  };

  return (
    <Modal transparent visible={visible} animationType="slide" onRequestClose={cancel}>
      <View style={styles.backdrop}>
        <Pressable accessibilityLabel="Cerrar" style={styles.scrim} onPress={cancel} />
        <View style={[styles.sheet, { paddingBottom: insets.bottom + space.md }]}>
          <ScrollView contentContainerStyle={styles.content}>
            <AppText variant="title">¿Cerrar sesión?</AppText>
            <AppText variant="label">
              Cerraremos tu sesión en esta aplicación. Después se abrirá el navegador para cerrar
              también la sesión web; ciérralo para volver.
            </AppText>
            {failed && (
              <Notice tone="error">
                No se pudo invalidar la sesión en el servidor. Sigues conectado; inténtalo de nuevo.
              </Notice>
            )}
            <View style={styles.option}>
              <View style={styles.optionText}>
                <AppText>En todos mis dispositivos</AppText>
                <AppText variant="caption">
                  También en otros teléfonos y en la web. Tarda unos segundos.
                </AppText>
              </View>
              <Switch
                accessibilityLabel="En todos mis dispositivos"
                value={everywhere}
                onValueChange={setEverywhere}
                trackColor={{ true: colors.primary, false: colors.border }}
                thumbColor={colors.surface}
              />
            </View>
            <Button label="Cerrar sesión" onPress={confirm} loading={pending} />
            <Button label="Cancelar" variant="secondary" onPress={cancel} />
          </ScrollView>
        </View>
      </View>
    </Modal>
  );
}

const styles = StyleSheet.create({
  backdrop: { flex: 1, justifyContent: "flex-end" },
  scrim: { ...StyleSheet.absoluteFill, backgroundColor: "rgba(15, 23, 42, 0.5)" },
  sheet: {
    maxHeight: "90%",
    backgroundColor: colors.surface,
    borderTopLeftRadius: radii.card,
    borderTopRightRadius: radii.card,
  },
  content: { padding: space.lg, gap: space.md },
  option: { minHeight: TOUCH_TARGET, flexDirection: "row", alignItems: "center", gap: space.md },
  optionText: { flex: 1 },
});
