import { CheckCircle2, Phone } from "lucide-react";

import { BrandLogo } from "@/components/brand-logo";
import { RaccoonIcon } from "@/components/raccoon-icon";

import { ServiceRequestButton } from "@/features/services/service-request-button";

import type { CompanyInfo } from "@/lib/api";

import { formatPhone, labelClass, phoneHref, primaryButton, secondaryButton } from "./about-ui";
import type { CompanyHighlight } from "./company-history";

export const AboutHero = ({
  company,
  highlights,
}: {
  company: CompanyInfo;
  highlights: CompanyHighlight[];
}) => {
  const foundedYear = highlights.find(({ label }) => label === "год основания")?.value;

  return (
    <section className="relative overflow-hidden rounded-3xl border border-slate-200 bg-gradient-to-br from-white via-white to-blue-50/70 p-6 shadow-sm sm:p-8 lg:p-10 dark:border-[#405b9c]/40 dark:from-[#0c142b] dark:via-[#0c142b] dark:to-[#101b38]">
      <div
        aria-hidden="true"
        className="pointer-events-none absolute -top-24 -right-20 size-72 rounded-full bg-blue-400/15 blur-3xl dark:bg-cyan-300/10"
      />
      <div className="relative grid gap-8 lg:grid-cols-[minmax(0,1.45fr)_minmax(0,0.55fr)] lg:items-center">
        <div>
          <p className="inline-flex items-center gap-2 rounded-full border border-blue-200 bg-blue-50/80 px-3 py-1 text-xs font-bold tracking-[0.16em] text-blue-700 uppercase dark:border-cyan-300/30 dark:bg-cyan-300/10 dark:text-cyan-200">
            <RaccoonIcon motion="peek" className="text-sm" />О компании
          </p>
          <h1 className="mt-4 text-3xl leading-[1.05] font-extrabold tracking-tight text-slate-950 sm:text-4xl md:text-5xl dark:text-white">
            {company.name}
          </h1>
          <p className="mt-4 max-w-2xl text-base leading-7 font-medium text-slate-600 sm:text-lg sm:leading-8 dark:text-slate-300">
            {company.description}
          </p>
          <div className="mt-6 flex flex-wrap gap-3">
            <ServiceRequestButton className={primaryButton} />
            {company.phone && (
              <a href={phoneHref(company.phone)} className={secondaryButton}>
                <Phone size={18} aria-hidden="true" />
                {formatPhone(company.phone)}
              </a>
            )}
          </div>
          <ul className="mt-6 flex flex-wrap gap-x-5 gap-y-2 text-sm font-semibold text-slate-600 dark:text-slate-300">
            {[
              ...(foundedYear ? [`С ${foundedYear} года`] : []),
              "Пушкино и Московская область",
              "Частным клиентам и бизнесу",
            ].map((item) => (
              <li key={item} className="inline-flex items-center gap-2">
                <CheckCircle2
                  size={16}
                  className="text-blue-600 dark:text-cyan-300"
                  aria-hidden="true"
                />
                {item}
              </li>
            ))}
          </ul>
        </div>

        <div className="rounded-2xl border border-blue-100 bg-white/85 p-5 shadow-sm dark:border-cyan-300/20 dark:bg-[#101b38]/90">
          <div className="flex items-center gap-3">
            <BrandLogo className="size-14 rounded-2xl border border-white/80 shadow-sm dark:border-[#304373]" />
            <div>
              <p className="text-base font-extrabold text-slate-950 dark:text-white">
                {company.name}
              </p>
              <p className="text-xs font-semibold text-slate-500 dark:text-[#a8b5d4]">
                Сервисный центр в Пушкино
              </p>
            </div>
          </div>
          {highlights.length > 0 && (
            <dl className="mt-5 grid grid-cols-2 gap-3">
              {highlights.map((highlight) => (
                <div
                  key={highlight.label}
                  className="rounded-xl border border-slate-200/70 bg-white/80 p-3 dark:border-[#405b9c]/30 dark:bg-[#0c142b]/70"
                >
                  <dt className={labelClass}>{highlight.label}</dt>
                  <dd className="mt-1 text-xl font-extrabold tracking-tight text-slate-950 dark:text-white">
                    {highlight.value}
                  </dd>
                </div>
              ))}
            </dl>
          )}
        </div>
      </div>
    </section>
  );
};
