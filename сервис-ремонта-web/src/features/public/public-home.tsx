import { useQuery } from "@tanstack/react-query";
import { Link } from "@tanstack/react-router";
import {
  ArrowRight,
  CheckCircle2,
  ClipboardList,
  Clock3,
  Mail,
  MapPin,
  Phone,
  Wrench,
} from "lucide-react";

import { PublicAuthTrigger, PublicSiteShell } from "@/components/public-site-shell";
import { RaccoonIcon } from "@/components/raccoon-icon";
import { Reveal } from "@/components/reveal";

import { CustomerOfferHomeBanners } from "@/features/campaigns/customer-offer-home-banners";
import { CUSTOMER_CATALOG_VISIBILITY_QUERY_KEY } from "@/features/catalog/catalog-visibility";
import { GuidesSection } from "@/features/guides/guides-section";
import { HolidayClosureBanner } from "@/features/holiday/holiday-closure-banner";
import { RepairOrderIntakeNotice } from "@/features/orders/repair-order-intake-notice";
import { HomeReviewShowcase } from "@/features/public/home-review-showcase";
import { HomeWorkStoriesShowcase } from "@/features/public/home-work-stories-showcase";
import { PageTurn } from "@/features/public/page-turn";
import { RepairScenes } from "@/features/public/repair-scenes";
import { pickHomeServicePrices } from "@/features/public/service-price-selection";
import { ServicePriceTicker } from "@/features/public/service-price-ticker";
import { TypewriterText } from "@/features/public/typewriter-text";
import { VkCommunityCard } from "@/features/public/vk-community-card";
import { SeasonalHomeBanner } from "@/features/seasonal/seasonal-home-banner";
import { getDisplayedSeason, useSeasonalTheme } from "@/features/seasonal/use-seasonal-theme";
import {
  formatServicePrice,
  getServiceDeviceLabels,
} from "@/features/services/service-catalog-model";

import {
  getCatalogVisibility,
  getCompany,
  getPublicServicePrices,
  getRepairOrderIntake,
} from "@/lib/api";

const steps = [
  {
    icon: ClipboardList,
    title: "Оставьте заявку",
    description:
      "Опишите устройство и неисправность. Аккаунт понадобится только для отправки заявки.",
  },
  {
    icon: Wrench,
    title: "Получите точную смету",
    description:
      "Мастер проведёт диагностику, администратор проверит смету, а сервис сообщит состав и стоимость работ до начала ремонта.",
  },
  {
    icon: CheckCircle2,
    title: "Следите за результатом",
    description: "Статус, переписка, документы и история обращения останутся в вашем аккаунте.",
  },
];

export const PublicHome = () => {
  const seasonalTheme = useSeasonalTheme();
  const companyQuery = useQuery({
    queryKey: ["public-company"],
    queryFn: ({ signal }) => getCompany(signal),
  });
  const orderIntakeQuery = useQuery({
    queryKey: ["repair-order-intake"],
    queryFn: ({ signal }) => getRepairOrderIntake(signal),
    staleTime: 0,
  });
  const catalogVisibilityQuery = useQuery({
    queryKey: CUSTOMER_CATALOG_VISIBILITY_QUERY_KEY,
    queryFn: ({ signal }) => getCatalogVisibility(signal),
  });
  const servicePricesQuery = useQuery({
    queryKey: ["public-service-prices"],
    queryFn: ({ signal }) => getPublicServicePrices(signal),
    staleTime: 60_000,
  });
  const company = companyQuery.data?.company;
  const services = pickHomeServicePrices(servicePricesQuery.data?.prices ?? [], 6);
  const servicesVisible = catalogVisibilityQuery.data?.servicesVisible !== false;
  const serviceName = company?.name ?? "ЕНОТ СЕРВИС";
  const activeSeason = getDisplayedSeason(seasonalTheme.data?.activeSeason);

  return (
    <PublicSiteShell>
      <HolidayClosureBanner phoneNumber={company?.phone} />
      <PageTurn>
        <section className="relative overflow-hidden border-b border-slate-200/70 dark:border-[#26365f]/70">
          <div className="mx-auto grid max-w-7xl gap-8 px-4 py-10 sm:py-14 md:px-8 md:py-20 lg:grid-cols-[1.05fr_0.95fr] lg:items-center lg:gap-10">
            <Reveal className="min-w-0">
              <div>
                <p className="inline-flex items-center gap-2 rounded-full border border-blue-200 bg-blue-50 px-3 py-1 text-xs font-bold tracking-[0.16em] text-blue-700 uppercase dark:border-cyan-400/30 dark:bg-cyan-400/10 dark:text-cyan-200">
                  <RaccoonIcon motion="peek" className="text-sm" />
                  Сервис ремонта техники
                </p>
                <h1 className="mt-5 max-w-3xl text-4xl leading-tight font-semibold tracking-tight text-slate-950 sm:text-5xl dark:text-white">
                  <TypewriterText text="Ремонт техники — понятно и без лишних шагов." />
                </h1>
                <p className="mt-5 max-w-2xl text-base leading-7 text-slate-600 dark:text-slate-300">
                  {company?.description ||
                    "Помогаем вернуть технику к работе, объясняем этапы ремонта и остаёмся на связи."}
                </p>
                <div className="mt-7 flex flex-wrap gap-3">
                  {orderIntakeQuery.data?.acceptingNewOrders === false ? (
                    <RepairOrderIntakeNotice phone={company?.phone} className="w-full" />
                  ) : (
                    <PublicAuthTrigger
                      intent="register"
                      nextPath="/orders"
                      className="inline-flex min-h-12 w-full items-center justify-center gap-2 rounded-xl bg-blue-600 px-5 font-semibold text-white shadow-sm transition hover:bg-blue-700 sm:w-auto"
                    >
                      Оформить заявку <ArrowRight size={18} aria-hidden="true" />
                    </PublicAuthTrigger>
                  )}
                  {servicesVisible && (
                    <a
                      href="#services"
                      className="inline-flex min-h-12 w-full items-center justify-center rounded-xl border border-slate-200 bg-white/80 px-5 font-semibold text-slate-700 transition hover:bg-slate-100 sm:w-auto dark:border-[#304373] dark:bg-[#0c142b]/70 dark:text-slate-200 dark:hover:bg-[#152449]"
                    >
                      Услуги сервиса
                    </a>
                  )}
                  {company?.phone && (
                    <a
                      href={`tel:${company.phone.replace(/[^\d+]/gu, "")}`}
                      aria-label={`Позвонить в сервис: ${company.phone}`}
                      className="inline-flex min-h-12 w-full items-center justify-center gap-2 rounded-xl border border-emerald-200 bg-white/80 px-5 font-semibold text-emerald-800 transition hover:bg-emerald-50 sm:w-auto dark:border-emerald-300/30 dark:bg-emerald-400/10 dark:text-emerald-100 dark:hover:bg-emerald-300/20"
                    >
                      <Phone size={17} aria-hidden="true" />
                      Позвонить
                    </a>
                  )}
                </div>
                <p className="mt-3 text-sm text-slate-500 dark:text-slate-400">
                  {serviceName} · аккаунт понадобится только при отправке заявки.
                </p>
              </div>
            </Reveal>
            <Reveal className="min-w-0" delay={0.12}>
              {activeSeason !== "NONE" ? (
                <SeasonalHomeBanner
                  season={activeSeason}
                  className="h-full min-h-[250px] sm:min-h-[300px] lg:min-h-[380px]"
                />
              ) : (
                <div className="relative overflow-hidden rounded-[2rem] border border-blue-100 bg-gradient-to-br from-blue-700 via-blue-600 to-cyan-500 p-7 text-white shadow-[0_24px_70px_rgba(37,99,235,0.18)] sm:p-9">
                  <div className="absolute -top-16 -right-16 size-56 rounded-full border border-white/20" />
                  <div className="relative">
                    <div className="grid size-14 place-items-center rounded-2xl bg-white/15 text-2xl backdrop-blur">
                      <RaccoonIcon motion="bounce" />
                    </div>
                    <h2 className="mt-10 max-w-md text-3xl leading-tight font-semibold">
                      Вы знаете, что происходит с вашей техникой.
                    </h2>
                    <div className="mt-7 grid gap-3 text-sm text-blue-50">
                      {[
                        "Диагностика до начала работ",
                        "Связь с сервисом в аккаунте",
                        "Чек и гарантия после ремонта",
                      ].map((item) => (
                        <p key={item} className="flex items-center gap-2">
                          <CheckCircle2
                            size={17}
                            className="shrink-0 text-cyan-200"
                            aria-hidden="true"
                          />
                          {item}
                        </p>
                      ))}
                    </div>
                  </div>
                </div>
              )}
            </Reveal>
          </div>
        </section>
      </PageTurn>

      <PageTurn>
        <RepairScenes />
      </PageTurn>

      <PageTurn>
        <CustomerOfferHomeBanners />
      </PageTurn>

      <PageTurn>
        <Reveal>
          <VkCommunityCard />
        </Reveal>
      </PageTurn>

      <PageTurn>
        <ServicePriceTicker />
      </PageTurn>

      {servicesVisible && (
        <PageTurn>
          <section id="services" className="mx-auto max-w-7xl scroll-mt-24 px-4 py-12 md:px-8">
            <div className="max-w-2xl">
              <p className="text-xs font-bold tracking-[0.18em] text-blue-600 uppercase dark:text-cyan-300">
                Услуги сервиса
              </p>
              <h2 className="mt-2 text-3xl font-semibold tracking-tight">
                <TypewriterText text="Чем можем помочь" />
              </h2>
              <p className="mt-2 text-sm leading-6 text-slate-500 dark:text-slate-400">
                Популярные работы с ценами из прайса. Итоговый состав согласуем после диагностики.
              </p>
            </div>
            {servicePricesQuery.isLoading ? (
              <p className="mt-6 text-sm text-slate-500 dark:text-slate-400">
                Загружаем актуальные цены…
              </p>
            ) : servicePricesQuery.isError ? (
              <div className="mt-6 flex flex-wrap items-center gap-3 text-sm text-rose-700 dark:text-rose-300">
                <p role="alert">Не удалось загрузить актуальный прайс.</p>
                <button
                  type="button"
                  onClick={() => void servicePricesQuery.refetch()}
                  className="min-h-10 rounded-lg border border-rose-300 px-3 font-semibold transition hover:bg-rose-50 dark:border-rose-300/30 dark:hover:bg-rose-300/10"
                >
                  Повторить
                </button>
              </div>
            ) : services.length === 0 ? (
              <p className="mt-6 text-sm text-slate-500 dark:text-slate-400">
                В прайсе пока нет опубликованных услуг.
              </p>
            ) : (
              <ul className="mt-6 grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
                {services.map((service) => (
                  <li key={service.id}>
                    <Reveal className="h-full">
                      <article className="flex h-full flex-col rounded-2xl border border-slate-200 bg-white/90 p-5 shadow-sm dark:border-[#405b9c]/40 dark:bg-[#0c142b]/90">
                        <div className="flex items-start gap-3">
                          <span className="grid size-10 shrink-0 place-items-center rounded-xl bg-blue-50 text-blue-700 dark:bg-blue-950/70 dark:text-cyan-200">
                            <Wrench size={20} aria-hidden="true" />
                          </span>
                          <h3 className="leading-6 font-semibold text-slate-900 dark:text-white">
                            {service.name}
                          </h3>
                        </div>
                        <ul className="mt-3 flex flex-wrap gap-1.5" aria-label="Подходит для">
                          {getServiceDeviceLabels(service.deviceTypes).map((label) => (
                            <li
                              key={label}
                              className="rounded-full bg-slate-100 px-2.5 py-1 text-xs font-medium text-slate-600 dark:bg-[#17264b] dark:text-slate-300"
                            >
                              {label}
                            </li>
                          ))}
                        </ul>
                        <p className="mt-4 flex items-baseline justify-between gap-3 border-t border-slate-100 pt-3 dark:border-[#26365f]">
                          <span className="text-xs text-slate-500 dark:text-slate-400">
                            Работа по прайсу
                          </span>
                          <strong className="text-lg font-semibold text-slate-950 tabular-nums dark:text-white">
                            {formatServicePrice(service.unitPriceRub)}
                          </strong>
                        </p>
                      </article>
                    </Reveal>
                  </li>
                ))}
              </ul>
            )}
            <div className="mt-5">
              <Link
                to="/uslugi"
                className="inline-flex items-center gap-2 text-sm font-semibold text-blue-700 hover:underline dark:text-cyan-200"
              >
                Все услуги и цены
                <ArrowRight size={16} aria-hidden="true" />
              </Link>
            </div>
          </section>
        </PageTurn>
      )}

      <PageTurn>
        <section
          id="steps"
          className="border-y border-slate-200/70 bg-white/45 dark:border-[#26365f]/70 dark:bg-[#080e20]/30"
        >
          <div className="mx-auto max-w-7xl px-4 py-12 md:px-8">
            <div className="max-w-2xl">
              <p className="text-xs font-bold tracking-[0.18em] text-blue-600 uppercase dark:text-cyan-300">
                Как всё проходит
              </p>
              <h2 className="mt-2 text-3xl font-semibold tracking-tight">
                <TypewriterText text="Три понятных шага" />
              </h2>
            </div>
            <div className="mt-6 grid gap-3 lg:grid-cols-3">
              {steps.map(({ icon: Icon, title, description }, index) => (
                <Reveal key={title} delay={index * 0.08} className="h-full">
                  <article className="h-full rounded-2xl border border-slate-200 bg-white/90 p-5 dark:border-[#405b9c]/40 dark:bg-[#0c142b]/90">
                    <div className="flex items-center gap-3">
                      <div className="grid size-10 place-items-center rounded-xl bg-blue-50 text-blue-700 dark:bg-[#17264b] dark:text-cyan-200">
                        <Icon size={20} aria-hidden="true" />
                      </div>
                      <span className="text-xs font-bold tracking-[0.16em] text-slate-400 uppercase">
                        0{index + 1}
                      </span>
                    </div>
                    <h3 className="mt-4 font-semibold">{title}</h3>
                    <p className="mt-2 text-sm leading-6 text-slate-500 dark:text-slate-400">
                      {description}
                    </p>
                  </article>
                </Reveal>
              ))}
            </div>
          </div>
        </section>
      </PageTurn>

      <PageTurn>
        <Reveal>
          <GuidesSection />
        </Reveal>
      </PageTurn>

      <PageTurn>
        <Reveal>
          <HomeReviewShowcase />
        </Reveal>
      </PageTurn>

      <PageTurn>
        <Reveal>
          <HomeWorkStoriesShowcase />
        </Reveal>
      </PageTurn>

      <PageTurn>
        <section id="contacts" className="mx-auto max-w-7xl scroll-mt-24 px-4 py-12 md:px-8">
          <Reveal>
            <div className="grid gap-5 rounded-[2rem] border border-blue-100 bg-blue-50/75 p-6 sm:p-8 lg:grid-cols-[1fr_auto] lg:items-center dark:border-cyan-400/20 dark:bg-[#0d1b38]/80">
              <div>
                <p className="text-xs font-bold tracking-[0.18em] text-blue-700 uppercase dark:text-cyan-200">
                  Контакты
                </p>
                <h2 className="mt-2 text-2xl font-semibold">
                  <TypewriterText text="Свяжитесь с сервисом" />
                </h2>
                <div className="mt-4 grid gap-3 text-sm text-slate-600 sm:grid-cols-2 dark:text-slate-300">
                  {company?.phone && (
                    <a href={`tel:${company.phone}`} className="flex items-center gap-2">
                      <Phone size={16} aria-hidden="true" /> {company.phone}
                    </a>
                  )}
                  {company?.email && (
                    <a href={`mailto:${company.email}`} className="flex items-center gap-2">
                      <Mail size={16} aria-hidden="true" /> {company.email}
                    </a>
                  )}
                  {company?.address && (
                    <p className="flex items-start gap-2 sm:col-span-2">
                      <MapPin size={16} className="mt-0.5 shrink-0" aria-hidden="true" />{" "}
                      {company.address}
                    </p>
                  )}
                  {company?.hours && (
                    <p className="flex items-start gap-2 sm:col-span-2">
                      <Clock3 size={16} className="mt-0.5 shrink-0" aria-hidden="true" />{" "}
                      {company.hours}
                    </p>
                  )}
                </div>
              </div>
              {orderIntakeQuery.data?.acceptingNewOrders === false ? (
                <p className="rounded-xl border border-amber-300/80 bg-amber-50 p-4 text-sm text-amber-950 dark:border-amber-700/60 dark:bg-amber-950/30 dark:text-amber-100">
                  Приём новых заявок временно приостановлен. Уже созданные заявки остаются доступны.
                </p>
              ) : (
                <PublicAuthTrigger
                  intent="register"
                  nextPath="/orders"
                  className="inline-flex min-h-12 items-center justify-center gap-2 rounded-xl bg-blue-600 px-5 font-semibold text-white hover:bg-blue-700"
                >
                  Оформить заявку <ArrowRight size={18} aria-hidden="true" />
                </PublicAuthTrigger>
              )}
            </div>
          </Reveal>
        </section>
      </PageTurn>
    </PublicSiteShell>
  );
};
