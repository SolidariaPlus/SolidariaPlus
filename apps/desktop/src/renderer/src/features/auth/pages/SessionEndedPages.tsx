import { Box, Button, Stack, Typography } from "@mui/material";
import { AuthShell, StatusBadge } from "@solidariaplus/ui";
import { PageHeading } from "@renderer/components/PageHeading";
import { useNavigate } from "react-router";
import type { SessionEnd } from "../context/ElectronAuthContext";

interface SessionEndedPageProps {
  readonly reason: SessionEnd;
}

export function SessionEndedPage({ reason }: SessionEndedPageProps) {
  const navigate = useNavigate();

  const handleSignIn = () => navigate("/signin", { replace: true });

  const config = {
    "signed-out": {
      title: "Sesión cerrada",
      description: "Has cerrado sesión correctamente.",
      tone: "info" as const,
    },
    expired: {
      title: "Sesión expirada",
      description: "Tu sesión ha expirado. Por favor, inicia sesión de nuevo.",
      tone: "warning" as const,
    },
  }[reason];

  return (
    <AuthShell aside={<Box />}>
      <Stack spacing={2.5} sx={{ my: { md: "auto" }, maxWidth: 420 }}>
        <StatusBadge tone={config.tone} />
        <PageHeading title={config.title} description={config.description} />
        <Button variant="contained" size="large" onClick={handleSignIn}>
          Iniciar sesión de nuevo
        </Button>
        <Box>
          <Typography variant="body2" color="text.secondary" align="center">
            ¿Necesitas ayuda? Acércate a la ventanilla de tu caja.
          </Typography>
        </Box>
      </Stack>
    </AuthShell>
  );
}
