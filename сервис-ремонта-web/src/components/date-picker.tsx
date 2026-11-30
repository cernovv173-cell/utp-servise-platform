"use client";

import * as Popover from "@radix-ui/react-popover";
import { CalendarDays } from "lucide-react";
import { useState } from "react";
import type { Matcher } from "react-day-picker";

import { Calendar } from "@/components/calendar";

import { classNames } from "@/lib/class-names";

export type DatePickerProps = {
  readonly ariaLabel: string;
  readonly className?: string;
  readonly disabled?: boolean;
  readonly disabledDates?: Matcher | Matcher[];
  readonly format?: Intl.DateTimeFormatOptions;
  readonly locale?: string;
  readonly onValueChange: (value: Date | undefined) => void;
  readonly placeholder?: string;
  readonly value?: Date;
};

export const DatePicker = ({
  ariaLabel,
  className,
  disabled = false,
  disabledDates,
  format = { day: "numeric", month: "long", year: "numeric" },
  locale,
  onValueChange,
  placeholder = "Choose a date",
  value,
}: DatePickerProps) => {
  const [open, setOpen] = useState(false);
  const label = value ? new Intl.DateTimeFormat(locale, format).format(value) : placeholder;

  return (
    <Popover.Root open={open} onOpenChange={setOpen}>
      <Popover.Trigger asChild>
        <button
          aria-expanded={open}
          aria-label={ariaLabel}
          className={classNames(
            "flex min-h-10 w-full items-center justify-between gap-3 rounded-lg border border-[#34497e] bg-[#101a33] px-3 py-2 text-left text-sm text-slate-100 shadow-sm outline-none hover:bg-[#16213f] focus-visible:ring-2 focus-visible:ring-sky-400 focus-visible:ring-offset-2 focus-visible:ring-offset-[#070b18] disabled:cursor-not-allowed disabled:opacity-50",
            className,
          )}
          disabled={disabled}
          type="button"
        >
          <span className={value ? undefined : "text-slate-400"}>{label}</span>
          <CalendarDays aria-hidden="true" className="size-4 shrink-0 text-slate-400" />
        </button>
      </Popover.Trigger>
      <Popover.Portal>
        <Popover.Content
          align="start"
          className="z-50 rounded-lg border border-[#34497e] bg-[#101a33] text-slate-100 shadow-lg outline-none"
          sideOffset={6}
        >
          <Calendar
            defaultMonth={value}
            disabled={disabledDates}
            mode="single"
            onSelect={(date) => {
              onValueChange(date);
              if (date) setOpen(false);
            }}
            selected={value}
          />
        </Popover.Content>
      </Popover.Portal>
    </Popover.Root>
  );
};
