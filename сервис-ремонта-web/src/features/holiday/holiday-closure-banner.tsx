import { useQuery } from "@tanstack/react-query";
import { Clock3, Phone, Snowflake } from "lucide-react";
import { useEffect, useState } from "react";

import { FlowingFireFrame } from "@/components/flowing-fire-frame";

import {
  DEFAULT_FLOWING_FIRE_SETTINGS,
  useFlowingFireSettings,
} from "@/features/visual-effects/use-flowing-fire-settings";

import { getClosureAnnouncement } from "@/lib/api";

import {
  CLOSURE_ANNOUNCEMENT_QUERY_KEY,
  getClosureScheduleText,
  getClosureStart,
  getHolidayClosurePhase,
  getHolidayCountdown,
} from "./holiday-closure";

type HolidayClosureBannerProps = {
  phoneNumber?: string;
  appearance?: "default" | "natural";
};

const countdownItems = [
  ["days", "ДНЕЙ"],
  ["hours", "ЧАСОВ"],
  ["minutes", "МИНУТ"],
  ["seconds", "СЕКУНД"],
] as const;

const maxAnnouncementCheckDelayMs = 24 * 60 * 60 * 1_000;

export const HolidayClosureBanner = ({
  phoneNumber,
  appearance = "default",
}: HolidayClosureBannerProps) => {
  const [now, setNow] = useState(() => Date.now());
  const fireSettingsQuery = useFlowingFireSettings();
  const fireEffect = fireSettingsQuery.data?.closure ?? DEFAULT_FLOWING_FIRE_SETTINGS.closure;
  const query = useQuery({
    queryKey: CLOSURE_ANNOUNCEMENT_QUERY_KEY,
    queryFn: ({ signal }) => getClosureAnnouncement(signal),
    staleTime: 0,
  });
  const settings = query.data;
  const phase = settings ? getHolidayClosurePhase(now, settings) : "upcoming";
  useEffect(() => {
    if (phase !== "upcoming" || !settings) return;
    const remaining = Math.max(0, getClosureStart(settings) - Date.now());
    const timeout = window.setTimeout(
      () => setNow(Date.now()),
      Math.min(remaining, maxAnnouncementCheckDelayMs),
    );
    return () => window.clearTimeout(timeout);
  }, [now, phase, settings]);

  useEffect(() => {
    if (phase === "closed") {
      const interval = window.setInterval(() => setNow(Date.now()), 1_000);
      return () => window.clearInterval(interval);
    }
  }, [phase]);

  const countdown = settings ? getHolidayCountdown(now, settings) : null;
  if (!settings?.enabled || !countdown) return null;

  const emergencyPhone = settings.phoneNumber.trim() || phoneNumber?.trim();
  const dialNumber = emergencyPhone?.replace(/[^\d+]/gu, "");

  if (appearance === "natural") {
    return (
      <section
        aria-label="График работы в новогодние праздники"
        className="mx-auto w-full max-w-7xl px-4 py-5 md:px-8"
      >
        <div className="grid gap-6 rounded-xl border border-amber-300 bg-amber-50 p-5 text-slate-900 sm:p-6 lg:grid-cols-[1fr_auto] lg:items-center">
          <div>
            <p className="text-sm font-semibold text-amber-900">{settings.title}</p>
            <h2 className="mt-2 text-2xl font-semibold tracking-tight">{settings.message}</h2>
            <p className="mt-2 max-w-2xl text-sm leading-6 text-slate-700">
              {getClosureScheduleText(settings)}
            </p>
            {dialNumber && (
              <a
                href={`tel:${dialNumber}`}
                className="mt-4 inline-flex min-h-11 items-center gap-2 rounded-md bg-blue-700 px-4 text-sm font-semibold text-white hover:bg-blue-800"
                aria-label={`Если заказ срочный, позвоните по номеру ${emergencyPhone}`}
              >
                <Phone size={17} aria-hidden="true" />
                Если заказ срочный — звоните: {emergencyPhone}
              </a>
            )}
          </div>
          <div className="min-w-60 border-t border-amber-200 pt-4 lg:border-t-0 lg:border-l lg:pt-0 lg:pl-6">
            <p className="text-sm font-semibold text-slate-700">До открытия</p>
            <div className="mt-3 grid grid-cols-4 gap-3">
              {countdownItems.map(([key, label]) => (
                <div key={key} className="text-center">
                  <p className="font-mono text-2xl font-semibold text-slate-900 tabular-nums">
                    {String(countdown[key]).padStart(2, "0")}
                  </p>
                  <p className="mt-1 text-[10px] font-semibold tracking-wide text-slate-600">
                    {label}
                  </p>
                </div>
              ))}
            </div>
          </div>
        </div>
      </section>
    );
  }

  return (
    <section
      aria-label="График работы в новогодние праздники"
      className="mx-auto w-full max-w-7xl px-4 py-5 md:px-8 md:py-7"
    >
      <FlowingFireFrame
        borderRadius="2rem"
        enabled={fireEffect.enabled}
        palette={fireEffect.palette}
      >
        <div className="relative isolate overflow-hidden rounded-[calc(2rem-3px)] bg-gradient-to-br from-blue-700 via-indigo-700 to-slate-950 p-6 text-white shadow-[0_24px_70px_rgba(30,64,175,0.25)] sm:p-9">
          <div className="pointer-events-none absolute -top-20 -right-14 size-64 rounded-full border border-white/10" />
          <div className="relative z-10 grid gap-8 lg:grid-cols-[1.1fr_0.9fr] lg:items-center">
            <div>
              <p className="inline-flex items-center gap-2 rounded-full border border-white/20 bg-white/10 px-3 py-1 text-xs font-bold tracking-[0.14em] uppercase">
                <Snowflake size={15} aria-hidden="true" />
                {settings.title}
              </p>
              <h2 className="mt-4 text-2xl font-semibold tracking-tight sm:text-3xl">
                {settings.message}
              </h2>
              <p className="mt-3 max-w-2xl text-sm leading-6 text-blue-100 sm:text-base">
                {getClosureScheduleText(settings)}
              </p>
              {dialNumber && (
                <a
                  href={`tel:${dialNumber}`}
                  className="mt-5 inline-flex min-h-11 items-center gap-2 rounded-xl border border-white/35 bg-white/10 px-4 text-sm font-semibold text-white transition hover:bg-white/20"
                  aria-label={`Если заказ срочный, позвоните по номеру ${emergencyPhone}`}
                >
                  <Phone size={17} aria-hidden="true" />
                  Если заказ срочный — звоните: {emergencyPhone}
                </a>
              )}
            </div>

            <div className="rounded-2xl border border-white/15 bg-slate-950/25 p-4 backdrop-blur sm:p-5">
              <p className="mb-3 flex items-center gap-2 text-xs font-bold tracking-[0.14em] text-blue-100 uppercase">
                <Clock3 size={15} aria-hidden="true" />
                До открытия
              </p>
              <div className="grid grid-cols-2 gap-2 sm:grid-cols-4">
                {countdownItems.map(([key, label]) => (
                  <div
                    key={key}
                    className="rounded-xl border border-white/10 bg-white/10 px-2 py-3 text-center"
                  >
                    <p className="font-mono text-3xl leading-none font-bold tabular-nums sm:text-4xl">
                      {String(countdown[key]).padStart(2, "0")}
                    </p>
                    <p className="mt-2 text-[10px] font-semibold tracking-[0.12em] text-blue-100 sm:text-xs">
                      {label}
                    </p>
                  </div>
                ))}
              </div>
            </div>
          </div>
        </div>
      </FlowingFireFrame>
    </section>
  );
};
