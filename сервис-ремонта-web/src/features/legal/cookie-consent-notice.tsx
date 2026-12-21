import { useState } from "react";

import { BrandLogo } from "@/components/brand-logo";

import {
  getCookieConsentStorage,
  hasActiveCookieConsent,
  saveCookieConsent,
} from "@/features/legal/cookie-consent";

export const CookieConsentNotice = ({ natural = false }: { natural?: boolean }) => {
  const [isVisible, setIsVisible] = useState(
    () => !hasActiveCookieConsent(getCookieConsentStorage()),
  );

  if (!isVisible) return null;

  const accept = () => {
    saveCookieConsent(getCookieConsentStorage());
    setIsVisible(false);
  };

  return (
    <aside
      aria-describedby="cookie-consent-description"
      aria-labelledby="cookie-consent-title"
      className="fixed inset-x-3 bottom-3 z-50 sm:inset-x-auto sm:bottom-5 sm:left-5 sm:w-[360px]"
      role="dialog"
    >
      <div
        className={`max-h-[calc(100dvh-1.5rem)] overflow-y-auto border border-slate-200/90 bg-white p-5 text-slate-900 dark:border-[#26365f]/90 dark:bg-[#0c142b]/95 dark:text-[#edf2ff] ${natural ? "rounded-xl shadow-[0_12px_32px_-16px_rgba(15,23,42,0.25)]" : "rounded-3xl shadow-[0_28px_70px_-24px_rgba(15,23,42,0.45)] backdrop-blur-md"}`}
      >
        <div className="flex items-center gap-2.5">
          <BrandLogo className="size-9 rounded-xl border border-slate-200 shadow-sm dark:border-[#304373]" />
          <span className="text-[11px] font-bold tracking-[0.14em] text-slate-500 uppercase dark:text-[#8b9ac0]">
            ЕНОТ СЕРВИС
          </span>
        </div>
        <h2
          className="mt-3 text-[19px] leading-[1.18] font-extrabold tracking-[-0.015em] text-slate-900 dark:text-[#edf2ff]"
          id="cookie-consent-title"
        >
          Используем куки и рекомендательные технологии
        </h2>
        <div
          className="mt-3 space-y-2 text-[13px] leading-[1.5] text-slate-600 dark:text-[#a8b5d4]"
          id="cookie-consent-description"
        >
          <p>Это чтобы сайт работал лучше.</p>
          <p>
            Оставаясь с нами, вы соглашаетесь на использование{" "}
            <a
              className="font-semibold text-blue-700 underline decoration-blue-300 underline-offset-2 transition-colors hover:text-blue-800 hover:decoration-blue-500 dark:text-cyan-300 dark:decoration-cyan-700 dark:hover:text-cyan-200"
              href="/cookie-policy.html"
            >
              файлов куки
            </a>
            .
          </p>
          <p>
            А ещё можно почитать, что такое{" "}
            <a
              className="font-semibold text-blue-700 underline decoration-blue-300 underline-offset-2 transition-colors hover:text-blue-800 hover:decoration-blue-500 dark:text-cyan-300 dark:decoration-cyan-700 dark:hover:text-cyan-200"
              href="/cookie-policy.html#recommendation-technologies"
            >
              рекомендательные технологии
            </a>
          </p>
        </div>
        <button
          className="mt-4 inline-flex h-11 w-full items-center justify-center rounded-xl bg-blue-600 text-sm font-semibold text-white shadow-sm shadow-blue-600/25 transition-colors hover:bg-blue-700 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-600 dark:shadow-none dark:focus-visible:outline-cyan-300"
          onClick={accept}
          type="button"
        >
          ОК
        </button>
      </div>
    </aside>
  );
};
