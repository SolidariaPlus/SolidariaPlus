import { Box, Button, Stack } from "@mui/material";
import {
  BOND_TYPES,
  MemberApiError,
  memberErrorMessage,
  type BondType,
  type CandidateRegistration,
  type RegisteredCandidate,
} from "@solidariaplus/member-api";
import { BackLink, FormField, NoticeBanner, SurfaceCard } from "@solidariaplus/ui";
import { useState, type FormEvent } from "react";
import { Link as RouterLink } from "react-router";
import { AppShell } from "../shell/AppShell";
import { PageTitle } from "../shell/PageTitle";
import { BOND_TYPE_LABELS, todayInGuayaquil } from "./labels";
import { useMemberApi } from "./MemberApiContext";
import { SelectField } from "./SelectField";

type Field = keyof CandidateRegistration;

const EMPTY: CandidateRegistration = {
  fullName: "",
  identityNumber: "",
  birthDate: "",
  phone: "",
  email: "",
  address: "",
  bondType: "COMMON_EMPLOYER",
  bondEvidenceDescription: "",
};

const TEXT_FIELDS: readonly {
  readonly name: Exclude<Field, "bondType">;
  readonly label: string;
  readonly type?: string;
  readonly maxLength: number;
}[] = [
  { name: "fullName", label: "Nombres y apellidos", maxLength: 255 },
  { name: "identityNumber", label: "Cédula", maxLength: 10 },
  { name: "birthDate", label: "Fecha de nacimiento", type: "date", maxLength: 10 },
  { name: "phone", label: "Teléfono", type: "tel", maxLength: 20 },
  { name: "email", label: "Correo electrónico", type: "email", maxLength: 255 },
  { name: "address", label: "Dirección", maxLength: 500 },
  { name: "bondEvidenceDescription", label: "Evidencia del vínculo común", maxLength: 1000 },
];

const FIELD_OF_CODE: Readonly<Record<string, Field>> = {
  IDENTITY_NUMBER_INVALID: "identityNumber",
  IDENTITY_NUMBER_ALREADY_REGISTERED: "identityNumber",
  BOND_TYPE_NOT_ACCEPTED: "bondType",
};

export function RegisterCandidatePage() {
  const [registered, setRegistered] = useState<RegisteredCandidate>();

  return (
    <AppShell>
      <BackLink component={RouterLink} to="/members">
        Volver a socios
      </BackLink>
      <Box sx={{ mt: 2 }}>
        <PageTitle
          title="Registrar candidato"
          description="El candidato queda pendiente hasta que se certifique su vínculo común y la Junta lo admita."
        />
      </Box>
      <Box sx={{ maxWidth: 640 }}>
        <SurfaceCard>
          {registered ? (
            <Stack spacing={2} sx={{ alignItems: "flex-start" }}>
              <NoticeBanner
                tone="success"
                title={`Candidato ${registered.memberNumber} registrado`}
              >
                La Junta directiva puede admitirlo cuando el vínculo común esté certificado.
              </NoticeBanner>
              <Button
                variant="contained"
                component={RouterLink}
                to={`/members/${registered.memberId}`}
              >
                Ver registro
              </Button>
              <Button variant="outlined" onClick={() => setRegistered(undefined)}>
                Registrar otro
              </Button>
            </Stack>
          ) : (
            <CandidateForm onRegistered={setRegistered} />
          )}
        </SurfaceCard>
      </Box>
    </AppShell>
  );
}

function CandidateForm({
  onRegistered,
}: {
  readonly onRegistered: (candidate: RegisteredCandidate) => void;
}) {
  const api = useMemberApi();
  const [values, setValues] = useState(EMPTY);
  const [errors, setErrors] = useState<Partial<Record<Field, string>>>({});
  const [bannerError, setBannerError] = useState<string>();
  const [pending, setPending] = useState(false);

  const change = (name: Field, value: string) => {
    setValues((current) => ({ ...current, [name]: value }));
    setErrors((current) => ({ ...current, [name]: undefined }));
  };

  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setBannerError(undefined);
    const missing = TEXT_FIELDS.filter(({ name }) => !values[name].trim());
    if (missing.length > 0) {
      setErrors(Object.fromEntries(missing.map(({ name }) => [name, "Este dato es obligatorio."])));
      return;
    }
    setPending(true);
    api
      .registerCandidate(values)
      .then(onRegistered)
      .catch((error: unknown) => {
        const code = error instanceof MemberApiError ? error.code : "";
        const field = FIELD_OF_CODE[code];
        if (field) {
          setErrors({ [field]: memberErrorMessage(error) });
          return;
        }
        if (error instanceof MemberApiError) {
          setErrors(
            Object.fromEntries(error.invalidFields.map((name) => [name, "Revisa este dato."])),
          );
        }
        setBannerError(memberErrorMessage(error));
      })
      .finally(() => setPending(false));
  };

  return (
    <Stack component="form" spacing={2.5} noValidate onSubmit={submit}>
      {bannerError && <NoticeBanner tone="error">{bannerError}</NoticeBanner>}
      {TEXT_FIELDS.map(({ name, label, type, maxLength }) => (
        <FormField
          key={name}
          label={label}
          type={type}
          value={values[name]}
          autoComplete="off"
          errorText={errors[name]}
          onChange={(event) =>
            change(
              name,
              name === "identityNumber"
                ? event.target.value.replace(/\D/g, "").slice(0, maxLength)
                : event.target.value,
            )
          }
          inputProps={{ maxLength, max: type === "date" ? todayInGuayaquil() : undefined }}
        />
      ))}
      <SelectField
        label="Vínculo común"
        value={values.bondType}
        errorText={errors.bondType}
        options={BOND_TYPES.map((value) => [value, BOND_TYPE_LABELS[value]] as const)}
        onChange={(value) => change("bondType", value as BondType)}
      />
      <Button
        type="submit"
        variant="contained"
        size="large"
        loading={pending}
        sx={{ alignSelf: "flex-start" }}
      >
        Registrar candidato
      </Button>
    </Stack>
  );
}
