import { useState } from "react";

import {
  getCookieConsentStorage,
  hasActiveCookieConsent,
  saveCookieConsent,
} from "@/features/legal/cookie-consent";

export const CookieConsentNotice = () => {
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
      className="fixed right-3 bottom-3 left-3 z-50 sm:right-auto sm:bottom-5 sm:left-5 sm:w-[340px]"
      role="dialog"
    >
      <div className="rounded-[26px] border border-white/10 bg-[#050505] p-5 text-white shadow-[0_24px_70px_rgba(0,0,0,0.55)]">
        <h2
          className="text-[21px] leading-[1.14] font-extrabold tracking-[-0.015em] text-white"
          id="cookie-consent-title"
        >
          Используем куки и рекомендательные технологии
        </h2>
        <div
          className="mt-4 space-y-2 text-[13.5px] leading-[1.45] text-white/95"
          id="cookie-consent-description"
        >
          <p>Это чтобы сайт работал лучше.</p>
          <p>
            Оставаясь с нами, вы соглашаетесь на использование{" "}
            <a
              className="font-medium underline decoration-white/70 underline-offset-2 hover:decoration-white"
              href="/cookie-policy.html"
            >
              файлов куки
            </a>
            .
          </p>
          <p>
            А ещё можно почитать, что такое{" "}
            <a
              className="font-medium underline decoration-white/70 underline-offset-2 hover:decoration-white"
              href="/cookie-policy.html#recommendation-technologies"
            >
              рекомендательные технологии
            </a>
          </p>
        </div>
        <button
          className="mt-5 h-12 w-full rounded-xl bg-[#1a73e8] text-base font-bold text-white transition-colors hover:bg-[#1668d6] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-white"
          onClick={accept}
          type="button"
        >
          ОК
        </button>
      </div>
    </aside>
  );
};
