import { Box, Button, Stack, Typography } from "@mui/material";
import { messageForCode } from "@solidariaplus/auth";
import { AuthShell, NoticeBanner } from "@solidariaplus/ui";
import { PageHeading } from "@renderer/components/PageHeading";
import { useLocation, useNavigate } from "react-router";
import { FullPageProgress } from "@renderer/components/FullPageProgress";

export interface SignInErrorState {
  readonly errorCode: string;
}

export function SignInErrorPage() {
  const location = useLocation();
  const navigate = useNavigate();
  const state = location.state as SignInErrorState | undefined;
  const errorCode = state?.errorCode;

  const handleRetry = () => navigate("/signin", { replace: true });

  if (!errorCode) {
    return <FullPageProgress message="Cargando…" />;
  }

  return (
    <AuthShell aside={<Box />}>
      <Stack spacing={2.5} sx={{ my: { md: "auto" }, maxWidth: 420 }}>
        <NoticeBanner tone="error" title="No pudimos iniciar tu sesión">
          {messageForCode(errorCode)}
        </NoticeBanner>
        <PageHeading
          title="Error al iniciar sesión"
          description="Inténtalo de nuevo o contacta a soporte si el problema persiste."
        />
        <Button variant="contained" size="large" onClick={handleRetry}>
          Reintentar
        </Button>
        <Box>
          <Typography variant="body2" color="text.secondary" align="center">
            ¿Es tu primera vez?{" "}
            <a href="/activate" style={{ color: "inherit" }}>
              Activa tu cuenta con el código de ventanilla
            </a>
          </Typography>
        </Box>
      </Stack>
    </AuthShell>
  );
}
