import type { ComponentProps } from "react";

export function TextField({
  label,
  error,
  optional,
  ...input
}: ComponentProps<"input"> & { label: string; error?: string; optional?: boolean; name: string }) {
  const errorId = `${input.name}-error`;
  return (
    <div>
      <label htmlFor={input.name} className="mb-1.5 block font-medium">
        {label} {optional && <span className="font-normal text-muted">(optional)</span>}
      </label>
      <input
        id={input.name}
        required={!optional}
        aria-invalid={error ? true : undefined}
        aria-describedby={error ? errorId : undefined}
        {...input}
        className="field"
      />
      {error && (
        <p id={errorId} className="mt-1.5 text-sm text-danger first-letter:uppercase">
          {error}
        </p>
      )}
    </div>
  );
}
