export const cardClass =
  "rounded-3xl border border-slate-200 bg-white/95 p-6 shadow-sm sm:p-8 dark:border-[#405b9c]/40 dark:bg-[#0c142b]/90 dark:shadow-[0_12px_36px_rgba(0,0,0,0.2)]";
export const primaryButton =
  "inline-flex min-h-12 items-center justify-center gap-2 rounded-xl bg-blue-600 px-5 text-sm font-semibold text-white shadow-sm transition hover:bg-blue-700 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-600";
export const secondaryButton =
  "inline-flex min-h-12 items-center justify-center gap-2 rounded-xl border border-slate-200 bg-white/80 px-5 text-sm font-semibold text-slate-700 transition hover:bg-slate-50 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-600 dark:border-[#405b9c]/40 dark:bg-[#101b38] dark:text-slate-100 dark:hover:bg-[#17264b]";
export const labelClass =
  "text-xs font-bold tracking-[0.1em] text-slate-500 uppercase dark:text-[#a8b5d4]";

export const phoneHref = (phone: string) => `tel:${phone.replace(/[^\d+]/gu, "")}`;

export const formatPhone = (phone: string) => {
  const digits = phone.replace(/\D/gu, "");
  if (digits.length === 11 && digits.startsWith("7")) {
    return `+7 (${digits.slice(1, 4)}) ${digits.slice(4, 7)}-${digits.slice(7, 9)}-${digits.slice(9, 11)}`;
  }
  return phone;
};

export const formatHours = (hours: string) => hours.replace(/(\d)\s*-\s*(\d)/gu, "$1–$2");
