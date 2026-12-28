"use client";

import { useEffect, useRef, useState, type ReactNode } from "react";

/** A button with a panel under it. Closes on Escape, on a click outside, and after a click on a link inside. */
export function Popover({
  label,
  trigger,
  className,
  onOpen,
  children,
}: {
  label: string;
  trigger: ReactNode;
  className: string;
  onOpen?: () => void;
  children: ReactNode;
}) {
  const [open, setOpen] = useState(false);
  const root = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!open) return;
    const onPointer = (event: PointerEvent) => {
      if (!root.current?.contains(event.target as Node)) setOpen(false);
    };
    const onKey = (event: KeyboardEvent) => {
      if (event.key === "Escape") setOpen(false);
    };
    document.addEventListener("pointerdown", onPointer);
    document.addEventListener("keydown", onKey);
    return () => {
      document.removeEventListener("pointerdown", onPointer);
      document.removeEventListener("keydown", onKey);
    };
  }, [open]);

  return (
    <div ref={root} className="sm:relative">
      <button
        type="button"
        aria-label={label}
        aria-expanded={open}
        className={className}
        onClick={() => {
          if (!open) onOpen?.();
          setOpen(!open);
        }}
      >
        {trigger}
      </button>
      {open && (
        <div
          className="absolute inset-x-4 top-15 z-40 overflow-hidden rounded-xl border border-line bg-white shadow-xl shadow-ink/10 sm:inset-x-auto sm:right-0 sm:top-13 sm:w-80"
          onClick={(event) => {
            if ((event.target as HTMLElement).closest("a")) setOpen(false);
          }}
        >
          {children}
        </div>
      )}
    </div>
  );
}
