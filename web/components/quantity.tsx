import { Minus, Plus } from "lucide-react";

export const MAX_QUANTITY = 10;

export function Quantity({
  value,
  max = MAX_QUANTITY,
  onChange,
  disabled,
  label,
}: {
  value: number;
  max?: number;
  onChange: (value: number) => void;
  disabled?: boolean;
  label: string;
}) {
  const button = "grid h-full w-11 place-items-center rounded-full hover:bg-wash disabled:opacity-30";
  return (
    <div role="group" aria-label={label} className="flex h-12 w-fit items-center rounded-full border border-ink/25">
      <button
        type="button"
        aria-label="One less"
        className={button}
        disabled={disabled || value <= 1}
        onClick={() => onChange(value - 1)}
      >
        <Minus className="size-4" aria-hidden />
      </button>
      <span className="w-7 text-center tabular-nums" aria-live="polite">
        {value}
      </span>
      <button
        type="button"
        aria-label="One more"
        className={button}
        disabled={disabled || value >= Math.min(max, MAX_QUANTITY)}
        onClick={() => onChange(value + 1)}
      >
        <Plus className="size-4" aria-hidden />
      </button>
    </div>
  );
}
