import { memberErrorMessage, type CertificateLink } from "@solidariaplus/member-api";
import * as WebBrowser from "expo-web-browser";
import { useEffect, useState } from "react";
import { AppText } from "../ui/AppText";
import { Button } from "../ui/Button";
import { Card } from "../ui/Card";
import { Notice } from "../ui/Notice";
import { useMemberApi } from "./MemberApiContext";

/** RN-01-11. */
export const CERTIFICATE_LEGAL_NOTICE =
  "El certificado respalda tus aportaciones acumuladas; no constituyen capital social.";

export function CertificateCard({ memberId }: { readonly memberId: string }) {
  const api = useMemberApi();
  const [link, setLink] = useState<CertificateLink>();
  const [error, setError] = useState<string>();
  const [pending, setPending] = useState(false);

  // A link that can no longer be used is discarded, so the next tap asks for a new one.
  useEffect(() => {
    if (!link) return;
    const timer = setTimeout(
      () => setLink(undefined),
      Math.max(0, link.expiresAt.getTime() - Date.now()),
    );
    return () => clearTimeout(timer);
  }, [link]);

  const request = () => {
    setError(undefined);
    setPending(true);
    api
      .getCertificateLink(memberId)
      .then(setLink)
      .catch((failure: unknown) => setError(memberErrorMessage(failure)))
      .finally(() => setPending(false));
  };

  const open = (url: string) => {
    setError(undefined);
    WebBrowser.openBrowserAsync(url).catch(() => setError("No pudimos abrir el certificado."));
  };

  return (
    <Card>
      <AppText variant="title">Certificado de aportación</AppText>
      <AppText variant="caption">{CERTIFICATE_LEGAL_NOTICE}</AppText>
      {error && <Notice tone="error">{error}</Notice>}
      {link ? (
        <>
          <Notice tone="info">El enlace vence en 5 minutos.</Notice>
          <Button
            label="Abrir certificado"
            icon="open-in-new"
            onPress={() => open(link.downloadUrl)}
          />
        </>
      ) : (
        <Button
          label="Descargar certificado"
          icon="file-download-outline"
          variant="secondary"
          loading={pending}
          onPress={request}
        />
      )}
    </Card>
  );
}
