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
  ShieldCheck,
  Wrench,
} from "lucide-react";

import { PublicAuthTrigger, PublicSiteShell } from "@/components/public-site-shell";

import { CustomerOfferHomeBanners } from "@/features/campaigns/customer-offer-home-banners";
import { CUSTOMER_CATALOG_VISIBILITY_QUERY_KEY } from "@/features/catalog/catalog-visibility";
import { GuidesSection } from "@/features/guides/guides-section";
import { HolidayClosureBanner } from "@/features/holiday/holiday-closure-banner";
import { RepairOrderIntakeNotice } from "@/features/orders/repair-order-intake-notice";
import { HomeReviewShowcase } from "@/features/public/home-review-showcase";
import { HomeWorkStoriesShowcase } from "@/features/public/home-work-stories-showcase";
import { ServicePriceTicker } from "@/features/public/service-price-ticker";
import { VkCommunityCard } from "@/features/public/vk-community-card";

import { getCatalogVisibility, getCompany, getRepairOrderIntake } from "@/lib/api";

const defaultServices = [
  "Диагностика компьютеров и ноутбуков",
  "Ремонт компьютеров и ноутбуков",
  "Настройка, профилактика и замена комплектующих",
];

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
      "Мастер проведёт диагностику, а сервис согласует с вами состав и стоимость работ до начала ремонта.",
  },
  {
    icon: CheckCircle2,
    title: "Следите за результатом",
    description: "Статус, переписка, документы и история обращения останутся в вашем аккаунте.",
  },
];

export const PublicHome = () => {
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
  const company = companyQuery.data?.company;
  const services = (company?.services.length ? company.services : defaultServices).slice(0, 3);
  const servicesVisible = catalogVisibilityQuery.data?.servicesVisible !== false;
  const phoneHref = company?.phone?.replace(/[^\d+]/gu, "");

  return (
    <PublicSiteShell appearance="natural">
      <HolidayClosureBanner appearance="natural" phoneNumber={company?.phone} />

      <section className="border-b border-slate-200 bg-white">
        <div className="mx-auto grid max-w-7xl gap-10 px-4 py-12 sm:py-16 md:px-8 md:py-20 lg:grid-cols-[1.15fr_0.85fr] lg:items-center lg:gap-16">
          <div className="min-w-0">
            <p className="text-sm font-semibold text-blue-700">
              ЕНОТ СЕРВИС <span className="px-1 text-slate-300">/</span> Пушкино
            </p>
            <h1 className="mt-4 max-w-3xl text-4xl leading-[1.08] font-semibold tracking-tight text-slate-950 sm:text-5xl lg:text-[3.5rem]">
              Ремонт компьютеров и ноутбуков
            </h1>
            <p className="mt-5 max-w-2xl text-base leading-7 text-slate-600 sm:text-lg">
              {company?.description ||
                "Диагностика, согласование стоимости до начала работ и связь с сервисом на каждом этапе."}
            </p>
            <div className="mt-7 flex flex-col gap-3 sm:flex-row sm:flex-wrap">
              {orderIntakeQuery.data?.acceptingNewOrders === false ? (
                <RepairOrderIntakeNotice
                  appearance="natural"
                  phone={company?.phone}
                  className="w-full"
                />
              ) : (
                <PublicAuthTrigger
                  intent="register"
                  nextPath="/orders"
                  className="inline-flex min-h-12 items-center justify-center gap-2 rounded-md bg-blue-700 px-5 font-semibold text-white transition hover:bg-blue-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-700"
                >
                  Оставить заявку <ArrowRight size={18} aria-hidden="true" />
                </PublicAuthTrigger>
              )}
              {company?.phone && (
                <a
                  href={`tel:${phoneHref}`}
                  aria-label={`Позвонить в сервис: ${company.phone}`}
                  className="inline-flex min-h-12 items-center justify-center gap-2 rounded-md border border-slate-300 bg-white px-5 font-semibold text-slate-800 transition hover:bg-slate-50 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-700"
                >
                  <Phone size={17} aria-hidden="true" />
                  Позвонить
                </a>
              )}
              {servicesVisible && (
                <a
                  href="#services"
                  className="inline-flex min-h-12 items-center justify-center rounded-md px-4 font-semibold text-blue-700 transition hover:bg-blue-50 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-700"
                >
                  Услуги и цены
                </a>
              )}
            </div>
            <p className="mt-4 text-sm text-slate-500">
              {company?.name ?? "ЕНОТ СЕРВИС"} · аккаунт понадобится только при отправке заявки.
            </p>
          </div>

          <aside className="border-t border-slate-200 pt-6 lg:border-t-0 lg:border-l lg:pt-0 lg:pl-9">
            <p className="text-xs font-bold tracking-[0.14em] text-slate-500 uppercase">
              Перед началом ремонта
            </p>
            <h2 className="mt-3 text-2xl leading-snug font-semibold tracking-tight text-slate-900">
              Сначала разбираемся — потом ремонтируем
            </h2>
            <ul className="mt-5 divide-y divide-slate-200 text-sm">
              {[
                "Проверяем устройство и причину неисправности",
                "Объясняем стоимость и согласуем работу с вами",
                "Показываем статус заявки в личном кабинете",
              ].map((item) => (
                <li key={item} className="flex gap-3 py-3 text-slate-700 first:pt-0 last:pb-0">
                  <CheckCircle2
                    size={18}
                    className="mt-0.5 shrink-0 text-blue-700"
                    aria-hidden="true"
                  />
                  <span>{item}</span>
                </li>
              ))}
            </ul>
            <div className="mt-6 grid gap-3 border-t border-slate-200 pt-5 text-sm text-slate-600 sm:grid-cols-2">
              {company?.hours && (
                <p className="flex items-start gap-2">
                  <Clock3 size={16} className="mt-0.5 shrink-0 text-slate-500" aria-hidden="true" />
                  {company.hours}
                </p>
              )}
              {company?.address && (
                <p className="flex items-start gap-2">
                  <MapPin size={16} className="mt-0.5 shrink-0 text-slate-500" aria-hidden="true" />
                  {company.address}
                </p>
              )}
            </div>
          </aside>
        </div>
      </section>

      <ServicePriceTicker natural />
      <CustomerOfferHomeBanners natural />

      {servicesVisible && (
        <section id="services" className="mx-auto max-w-7xl scroll-mt-24 px-4 py-14 md:px-8">
          <div className="max-w-2xl">
            <p className="text-sm font-semibold text-blue-700">Услуги сервиса</p>
            <h2 className="mt-2 text-3xl font-semibold tracking-tight text-slate-950">
              Чем можем помочь
            </h2>
            <p className="mt-3 text-sm leading-6 text-slate-600">
              Точный состав и стоимость работ согласуем после диагностики.
            </p>
          </div>
          <div className="mt-7 grid gap-3 md:grid-cols-3">
            {services.map((service, index) => {
              const Icon = index === 0 ? ShieldCheck : Wrench;
              return (
                <article
                  key={service}
                  className="h-full rounded-xl border border-slate-200 bg-white p-5"
                >
                  <div className="grid size-10 place-items-center rounded-lg bg-slate-100 text-slate-700">
                    <Icon size={20} aria-hidden="true" />
                  </div>
                  <h3 className="mt-4 font-semibold text-slate-900">{service}</h3>
                  <p className="mt-2 text-sm leading-6 text-slate-600">
                    Стоимость сообщим до начала ремонта.
                  </p>
                </article>
              );
            })}
          </div>
          <Link
            to="/uslugi"
            className="mt-5 inline-flex min-h-10 items-center gap-2 text-sm font-semibold text-blue-700 hover:underline"
          >
            Все услуги и цены <ArrowRight size={16} aria-hidden="true" />
          </Link>
        </section>
      )}

      <section id="steps" className="border-y border-slate-200 bg-slate-50">
        <div className="mx-auto max-w-7xl px-4 py-14 md:px-8">
          <div className="max-w-2xl">
            <p className="text-sm font-semibold text-blue-700">Как всё проходит</p>
            <h2 className="mt-2 text-3xl font-semibold tracking-tight text-slate-950">
              Три понятных шага
            </h2>
          </div>
          <ol className="mt-7 grid gap-6 lg:grid-cols-3">
            {steps.map(({ icon: Icon, title, description }, index) => (
              <li key={title} className="border-t border-slate-300 pt-4">
                <div className="flex items-center gap-3 text-sm font-semibold text-slate-500">
                  <span className="grid size-9 place-items-center rounded-lg bg-white text-slate-700">
                    <Icon size={18} aria-hidden="true" />
                  </span>
                  <span>0{index + 1}</span>
                </div>
                <h3 className="mt-4 font-semibold text-slate-900">{title}</h3>
                <p className="mt-2 text-sm leading-6 text-slate-600">{description}</p>
              </li>
            ))}
          </ol>
        </div>
      </section>

      <VkCommunityCard natural />
      <GuidesSection natural />
      <HomeReviewShowcase />
      <HomeWorkStoriesShowcase />

      <section id="contacts" className="mx-auto max-w-7xl scroll-mt-24 px-4 py-14 md:px-8">
        <div className="grid gap-6 border-t border-slate-200 pt-8 lg:grid-cols-[1fr_auto] lg:items-center">
          <div>
            <p className="text-sm font-semibold text-blue-700">Контакты</p>
            <h2 className="mt-2 text-3xl font-semibold tracking-tight text-slate-950">
              Свяжитесь с сервисом
            </h2>
            <div className="mt-4 grid gap-3 text-sm text-slate-600 sm:grid-cols-2">
              {company?.phone && (
                <a
                  href={`tel:${phoneHref}`}
                  className="flex items-center gap-2 hover:text-blue-700"
                >
                  <Phone size={16} aria-hidden="true" /> {company.phone}
                </a>
              )}
              {company?.email && (
                <a
                  href={`mailto:${company.email}`}
                  className="flex items-center gap-2 hover:text-blue-700"
                >
                  <Mail size={16} aria-hidden="true" /> {company.email}
                </a>
              )}
              {company?.address && (
                <p className="flex items-start gap-2 sm:col-span-2">
                  <MapPin size={16} className="mt-0.5 shrink-0" aria-hidden="true" />
                  {company.address}
                </p>
              )}
              {company?.hours && (
                <p className="flex items-start gap-2 sm:col-span-2">
                  <Clock3 size={16} className="mt-0.5 shrink-0" aria-hidden="true" />
                  {company.hours}
                </p>
              )}
            </div>
          </div>
          {orderIntakeQuery.data?.acceptingNewOrders === false ? (
            <p className="max-w-md rounded-lg border border-amber-300 bg-amber-50 p-4 text-sm text-amber-950">
              Приём новых заявок временно приостановлен. Уже созданные заявки остаются доступны.
            </p>
          ) : (
            <PublicAuthTrigger
              intent="register"
              nextPath="/orders"
              className="inline-flex min-h-12 items-center justify-center gap-2 rounded-md bg-blue-700 px-5 font-semibold text-white transition hover:bg-blue-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-700"
            >
              Оставить заявку <ArrowRight size={18} aria-hidden="true" />
            </PublicAuthTrigger>
          )}
        </div>
      </section>
    </PublicSiteShell>
  );
};
