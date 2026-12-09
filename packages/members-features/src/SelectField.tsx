import { FormControl, FormHelperText, FormLabel, NativeSelect, OutlinedInput } from "@mui/material";
import { useId } from "react";

export interface SelectFieldProps {
  readonly label: string;
  readonly value: string;
  readonly options: readonly (readonly [string, string])[];
  readonly errorText?: string;
  readonly onChange: (value: string) => void;
}

export function SelectField({ label, value, options, errorText, onChange }: SelectFieldProps) {
  const id = useId();
  return (
    <FormControl fullWidth error={Boolean(errorText)}>
      <FormLabel htmlFor={id}>{label}</FormLabel>
      <NativeSelect
        value={value}
        onChange={(event) => onChange(event.target.value)}
        input={<OutlinedInput />}
        inputProps={{ id }}
      >
        {options.map(([option, text]) => (
          <option key={option} value={option}>
            {text}
          </option>
        ))}
      </NativeSelect>
      {errorText && <FormHelperText>{errorText}</FormHelperText>}
    </FormControl>
  );
}
