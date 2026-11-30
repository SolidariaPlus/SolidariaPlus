import { Stack, Typography } from "@mui/material";

interface PageHeadingProps {
  readonly title: string;
  readonly description?: string;
}

export function PageHeading({ title, description }: PageHeadingProps) {
  return (
    <Stack spacing={0.5} sx={{ alignItems: "center", textAlign: "center" }}>
      <Typography variant="h5" sx={{ fontWeight: 600 }}>
        {title}
      </Typography>
      {description && (
        <Typography variant="body1" color="text.secondary">
          {description}
        </Typography>
      )}
    </Stack>
  );
}
