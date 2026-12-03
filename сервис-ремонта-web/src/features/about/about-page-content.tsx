import { Link } from "@tanstack/react-router";
import {
  ArrowRight,
  Building2,
  CheckCircle2,
  Clock3,
  ExternalLink,
  History,
  Images,
  Mail,
  MapPin,
  Phone,
  Share2,
  Wrench,
} from "lucide-react";
import type { ReactNode } from "react";

import { CampaignPlacement } from "@/features/campaigns/campaign-banner";

import type { CompanyInfo } from "@/lib/api";

import { AboutHero } from "./about-hero";
import {
  cardClass,
  formatHours,
  formatPhone,
  labelClass,
  phoneHref,
} from "./about-ui";
import { extractCompanyHighlights, parseCompanyHistory } from "./company-history";
import { classifyCompanyMedia } from "./company-media";

const SectionHeading = ({
  icon,
  title,
  subtitle,
}: {
  icon: ReactNode;
  title: string;
  subtitle?: string;
}) => (
  <div className="flex items-start gap-3">
    <span className="grid size-11 shrink-0 place-items-center rounded-2xl bg-blue-600/10 text-blue-700 dark:bg-cyan-300/10 dark:text-cyan-200">
      {icon}
    </span>
    <div>
      <h2 className="text-2xl leading-tight font-bold tracking-tight text-slate-950 dark:text-white">
        {title}
      </h2>
      {subtitle && (
        <p className="mt-1 text-sm leading-6 font-medium text-slate-500 dark:text-slate-400">
          {subtitle}
        </p>
      )}
    </div>
  </div>
);

const ContactsCard = ({ company }: { company: CompanyInfo }) => (
  <section className={cardClass}>
    <SectionHeading
      icon={<Phone size={20} aria-hidden="true" />}
      title="Контакты"
      subtitle="Позвоните или напишите — подскажем по ремонту."
    />
    <div className="mt-5 space-y-5">
      {company.phone && (
        <div>
          <p className={labelClass}>Телефон</p>
          <a
            href={phoneHref(company.phone)}
            className="mt-1 inline-flex text-xl font-extrabold tracking-tight text-slate-950 transition hover:text-blue-700 dark:text-white dark:hover:text-cyan-200"
          >
            {formatPhone(company.phone)}
          </a>
        </div>
      )}
      {company.email && (
        <div>
          <p className={labelClass}>Почта</p>
          <a
            href={`mailto:${company.email}`}
            className="mt-1 inline-flex text-base font-semibold break-all text-slate-800 transition hover:text-blue-700 dark:text-slate-100 dark:hover:text-cyan-200"
          >
            {company.email}
          </a>
        </div>
      )}
      {company.address && (
        <div className="flex gap-3">
          <MapPin
            size={20}
            className="mt-0.5 shrink-0 text-blue-600 dark:text-cyan-300"
            aria-hidden="true"
          />
          <div>
            <p className={labelClass}>Адрес</p>
            <p className="mt-1 text-base leading-6 font-semibold text-slate-800 dark:text-slate-100">
              {company.address}
            </p>
          </div>
        </div>
      )}
      {company.hours && (
        <div className="flex gap-3">
          <Clock3
            size={20}
            className="mt-0.5 shrink-0 text-blue-600 dark:text-cyan-300"
            aria-hidden="true"
          />
          <div>
            <p className={labelClass}>Часы работы</p>
            <p className="mt-1 text-base font-semibold text-slate-800 dark:text-slate-100">
              {formatHours(company.hours)}
            </p>
          </div>
        </div>
      )}
    </div>
    <div className="mt-6 grid gap-2">
      {company.phone && (
        <a
          href={phoneHref(company.phone)}
          className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl bg-blue-600 px-4 text-sm font-semibold text-white transition hover:bg-blue-700"
        >
          <Phone size={17} aria-hidden="true" />
          Позвонить
        </a>
      )}
      {company.email && (
        <a
          href={`mailto:${company.email}`}
          className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl border border-slate-200 bg-white/80 px-4 text-sm font-semibold text-slate-700 transition hover:bg-slate-50 dark:border-[#405b9c]/40 dark:bg-[#101b38] dark:text-slate-100 dark:hover:bg-[#17264b]"
        >
          <Mail size={17} aria-hidden="true" />
          Написать
        </a>
      )}
    </div>
    {company.socials.length > 0 && (
      <div className="mt-5 flex flex-wrap gap-2">
        {company.socials.map((social) => (
          <a
            key={social.url}
            href={social.url}
            target="_blank"
            rel="noreferrer"
            className="inline-flex items-center gap-2 rounded-xl bg-slate-100 px-3 py-2 text-xs font-semibold text-slate-700 transition hover:bg-slate-200 dark:bg-[#17264b] dark:text-slate-100 dark:hover:bg-[#1b2b52]"
          >
            <Share2 size={14} aria-hidden="true" />
            {social.label}
          </a>
        ))}
      </div>
    )}
  </section>
);

const RequisitesCard = ({ requisites }: { requisites: string }) => (
  <section className={cardClass}>
    <SectionHeading icon={<Building2 size={20} aria-hidden="true" />} title="Реквизиты" />
    <p className="mt-4 text-sm leading-7 font-medium whitespace-pre-line text-slate-700 dark:text-slate-200">
      {requisites}
    </p>
  </section>
);

export const AboutPageContent = ({
  company,
  isLoading,
  isError,
  onRetry,
  servicesVisible,
}: {
  company?: CompanyInfo;
  isLoading: boolean;
  isError: boolean;
  onRetry: () => void;
  servicesVisible: boolean;
}) => {
  if (isLoading) {
    return (
      <div aria-busy="true" aria-label="Загружаем информацию о компании" className="space-y-6">
        <div className="h-72 animate-pulse rounded-3xl bg-slate-200/70 dark:bg-slate-800/70" />
        <div className="grid gap-6 lg:grid-cols-[minmax(0,1.5fr)_minmax(0,0.85fr)]">
          <div className="h-80 animate-pulse rounded-3xl bg-slate-200/60 dark:bg-slate-800/60" />
          <div className="h-72 animate-pulse rounded-3xl bg-slate-200/60 dark:bg-slate-800/60" />
        </div>
      </div>
    );
  }

  if (isError || !company) {
    return (
      <div
        role="alert"
        className="rounded-3xl border border-rose-200 bg-rose-50/80 p-6 dark:border-rose-300/30 dark:bg-rose-400/10"
      >
        <h1 className="text-xl font-bold text-rose-900 dark:text-rose-100">
          Не удалось загрузить раздел о компании
        </h1>
        <p className="mt-2 text-base leading-7 font-medium text-rose-800 dark:text-rose-100/90">
          Проверьте соединение и попробуйте ещё раз.
        </p>
        <button
          type="button"
          onClick={onRetry}
          className="mt-4 inline-flex min-h-11 items-center justify-center rounded-xl bg-rose-600 px-5 text-sm font-semibold text-white transition hover:bg-rose-700"
        >
          Повторить
        </button>
      </div>
    );
  }

  const historyBlocks = parseCompanyHistory(company.history);
  const highlights = extractCompanyHighlights(company.history);
  const media = company.mediaUrls.map((url) => classifyCompanyMedia(url));
  const visualMedia = media.filter((item) => item.kind !== "link");
  const externalLinks = media.filter((item) => item.kind === "link");

  return (
    <div className="space-y-6">
      <AboutHero company={company} highlights={highlights} />
      <CampaignPlacement placement="ABOUT" />

      <div className="grid gap-6 lg:grid-cols-[minmax(0,1.5fr)_minmax(0,0.85fr)]">
        <div className="space-y-6">
          <section className={cardClass}>
            <SectionHeading
              icon={<History size={20} aria-hidden="true" />}
              title="Наша история"
              subtitle="Как небольшая мастерская выросла в сервисный центр."
            />
            {historyBlocks.length > 0 ? (
              <div className="mt-5 space-y-5">
                {historyBlocks.map((block, index) => {
                  const key = `${block.kind}-${index}`;
                  if (block.kind === "heading") {
                    return (
                      <h3
                        key={key}
                        className="pt-2 text-lg font-bold tracking-tight text-slate-950 dark:text-white"
                      >
                        {block.text}
                      </h3>
                    );
                  }
                  if (block.kind === "list") {
                    return (
                      <ul key={key} className="space-y-3">
                        {block.items.map((item) => (
                          <li
                            key={item}
                            className="flex items-start gap-3 text-base leading-7 font-semibold text-slate-800 dark:text-slate-100"
                          >
                            <CheckCircle2
                              className="mt-0.5 size-5 shrink-0 text-blue-600 dark:text-cyan-300"
                              aria-hidden="true"
                            />
                            <span>{item}</span>
                          </li>
                        ))}
                      </ul>
                    );
                  }
                  return (
                    <p
                      key={key}
                      className="text-base leading-8 font-medium text-slate-700 dark:text-slate-200"
                    >
                      {block.text}
                    </p>
                  );
                })}
              </div>
            ) : (
              <p className="mt-4 text-base leading-8 font-medium text-slate-700 dark:text-slate-200">
                Мы помогаем возвращать технику к работе и заботимся о каждом обращении.
              </p>
            )}
          </section>

          {servicesVisible && company.services.length > 0 && (
            <section className={cardClass}>
              <div className="flex flex-wrap items-end justify-between gap-3">
                <SectionHeading
                  icon={<Wrench size={20} aria-hidden="true" />}
                  title="Услуги"
                  subtitle="Частным клиентам и организациям."
                />
                <Link
                  to="/uslugi"
                  className="inline-flex min-h-10 items-center gap-1.5 text-sm font-semibold text-blue-700 transition hover:text-blue-800 dark:text-cyan-300 dark:hover:text-cyan-200"
                >
                  Все услуги
                  <ArrowRight size={16} aria-hidden="true" />
                </Link>
              </div>
              <ul className="mt-5 grid gap-3 sm:grid-cols-2">
                {company.services.map((service) => (
                  <li
                    key={service}
                    className="flex items-start gap-3 rounded-2xl border border-slate-200/80 bg-slate-50/70 p-4 dark:border-[#405b9c]/30 dark:bg-[#101b38]"
                  >
                    <span className="grid size-10 shrink-0 place-items-center rounded-xl bg-blue-600/10 text-blue-700 dark:bg-cyan-300/10 dark:text-cyan-200">
                      <Wrench size={18} aria-hidden="true" />
                    </span>
                    <span className="text-base leading-6 font-semibold text-slate-800 dark:text-slate-100">
                      {service}
                    </span>
                  </li>
                ))}
              </ul>
            </section>
          )}

          {visualMedia.length > 0 && (
            <section className={cardClass}>
              <SectionHeading
                icon={<Images size={20} aria-hidden="true" />}
                title="Фото и видео"
                subtitle="Как работает сервисный центр."
              />
              <div className="mt-5 grid gap-3 sm:grid-cols-2">
                {visualMedia.map((item) =>
                  item.kind === "video" ? (
                    <video
                      key={item.url}
                      src={item.url}
                      controls
                      preload="metadata"
                      aria-label={item.label}
                      className="aspect-video w-full rounded-2xl border border-slate-200 bg-slate-950 dark:border-[#405b9c]/40"
                    />
                  ) : (
                    <img
                      key={item.url}
                      src={item.url}
                      alt={item.label}
                      loading="lazy"
                      decoding="async"
                      className="aspect-[4/3] w-full rounded-2xl border border-slate-200 object-cover dark:border-[#405b9c]/40"
                    />
                  ),
                )}
              </div>
            </section>
          )}

          {externalLinks.length > 0 && (
            <section className={cardClass}>
              <SectionHeading
                icon={<ExternalLink size={20} aria-hidden="true" />}
                title="Мы в сети"
                subtitle="Новости, полезные материалы и ответы на вопросы."
              />
              <ul className="mt-5 space-y-3">
                {externalLinks.map((item) => (
                  <li key={item.url}>
                    <a
                      href={item.url}
                      target="_blank"
                      rel="noreferrer"
                      className="group flex items-center justify-between gap-3 rounded-2xl border border-slate-200/80 bg-white/70 p-4 transition hover:border-blue-300 hover:bg-blue-50/60 dark:border-[#405b9c]/30 dark:bg-[#101b38] dark:hover:border-cyan-300/40 dark:hover:bg-[#17264b]"
                    >
                      <span className="flex min-w-0 items-center gap-3">
                        <span className="grid size-10 shrink-0 place-items-center rounded-xl bg-blue-600/10 text-blue-700 dark:bg-cyan-300/10 dark:text-cyan-200">
                          <ExternalLink size={18} aria-hidden="true" />
                        </span>
                        <span className="truncate text-base font-semibold text-slate-800 dark:text-slate-100">
                          {item.label}
                        </span>
                      </span>
                      <ArrowRight
                        size={16}
                        className="shrink-0 text-slate-400 transition group-hover:translate-x-0.5 group-hover:text-blue-600 dark:group-hover:text-cyan-300"
                        aria-hidden="true"
                      />
                    </a>
                  </li>
                ))}
              </ul>
            </section>
          )}
        </div>

        <aside className="space-y-6 lg:sticky lg:top-24 lg:self-start">
          <ContactsCard company={company} />
          {company.requisites && <RequisitesCard requisites={company.requisites} />}
        </aside>
      </div>
    </div>
  );
};
