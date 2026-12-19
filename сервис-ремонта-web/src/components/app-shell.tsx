import { useQueryClient } from "@tanstack/react-query";
import { Link } from "@tanstack/react-router";
import { LogOut, Plus } from "lucide-react";
import type { ReactNode } from "react";

import { AppInstallButton } from "@/components/app-install-button";
import { BrandLogo } from "@/components/brand-logo";

import { AdminOrderCreate } from "@/features/admin/admin-order-create";
import { IncomingOrderNotifications } from "@/features/admin/incoming-order-notifications";
import { RepairChatNotifications } from "@/features/admin/repair-chat-notifications";
import { SupportChatNotifications } from "@/features/admin/support-chat-notifications";
import { useAuth } from "@/features/auth/auth-context";
import { createPublicAuthHref } from "@/features/auth/public-auth-entry";
import { hasPermission } from "@/features/auth/staff-access";
import { CustomerEventNotifications } from "@/features/customer/customer-event-notifications";
import { CustomerPhoneGate } from "@/features/customer/customer-phone-gate";
import {
  getHelpNavigationLinksForUser,
  getNavigationGroupsForUser,
} from "@/features/navigation/navigation-model";
import {
  DesktopSectionNavigation,
  DnsConfiguratorLink,
  MobileSectionNavigation,
} from "@/features/navigation/section-navigation";

import { useNoindex } from "@/lib/use-noindex";

const AuthRequiredNotice = () => {
  useNoindex("Вход в аккаунт — ЕНОТ СЕРВИС");

  return (
    <main className="grid min-h-dvh place-items-center bg-slate-50/35 p-6 dark:bg-slate-950/35">
      <section className="w-full max-w-lg rounded-3xl border border-slate-200 bg-white/90 p-8 text-center shadow-sm backdrop-blur-sm dark:border-slate-800 dark:bg-slate-900/90">
        <BrandLogo className="mx-auto size-14 rounded-2xl border border-slate-200" />
        <h1 className="mt-5 text-2xl font-semibold text-slate-950 dark:text-white">
          Войдите в ЕНОТ СЕРВИС
        </h1>
        <p className="mt-2 text-sm leading-6 text-slate-600 dark:text-slate-300">
          Заявки, история ремонта и новости доступны после входа в аккаунт.
        </p>
        <a
          href={createPublicAuthHref("login")}
          className="mt-6 inline-flex min-h-11 items-center rounded-xl bg-blue-600 px-5 font-semibold text-white hover:bg-blue-700"
        >
          Войти или зарегистрироваться
        </a>
        <div className="mt-4">
          <AppInstallButton />
        </div>
      </section>
    </main>
  );
};

export const AppShell = ({ active, children }: { active: string; children: ReactNode }) => {
  const { user, ready, logout } = useAuth();
  const queryClient = useQueryClient();

  if (!ready)
    return (
      <div className="grid min-h-dvh place-items-center text-slate-500">Загружаем профиль…</div>
    );
  if (!user) return <AuthRequiredNotice />;

  const navigationGroups = getNavigationGroupsForUser(user);
  const helpNavigationLinks = getHelpNavigationLinksForUser(user);
  return (
    <div className="app-shell min-h-dvh bg-slate-50/45 text-slate-900 dark:bg-transparent dark:text-[#edf2ff] print:bg-white print:text-black">
      <aside className="fixed inset-y-0 left-0 z-20 hidden w-60 flex-col border-r border-slate-200 bg-white px-4 py-5 shadow-sm lg:flex dark:border-[#26365f] dark:bg-[#080e20]/95 dark:shadow-[8px_0_38px_rgba(0,0,0,0.22)] print:hidden">
        <Link
          to="/"
          className="flex shrink-0 items-center gap-2.5 px-3 text-lg font-extrabold tracking-tight whitespace-nowrap"
        >
          <BrandLogo className="size-10 rounded-xl border border-slate-200 shadow-[0_0_24px_rgba(83,121,255,0.22)] dark:border-[#304373]" />
          ЕНОТ СЕРВИС
        </Link>
        <DesktopSectionNavigation
          active={active}
          groups={navigationGroups}
          helpLinks={helpNavigationLinks}
        />
        <div className="mt-2 shrink-0 space-y-1 border-t border-slate-100 pt-2 dark:border-[#26365f]">
          <DnsConfiguratorLink />
          <div className="flex items-center gap-2 rounded-xl px-3 py-1">
            <div className="min-w-0 flex-1">
              <p className="truncate text-sm leading-5 font-semibold">{user.displayName}</p>
              <p className="truncate text-xs text-slate-500">{user.email ?? "вход через МАКС"}</p>
            </div>
            <button
              onClick={logout}
              aria-label="Выйти"
              title="Выйти"
              className="grid size-9 shrink-0 place-items-center rounded-lg text-slate-500 transition hover:bg-slate-100 hover:text-slate-700 dark:hover:bg-slate-800 dark:hover:text-slate-200"
            >
              <LogOut size={17} aria-hidden="true" />
            </button>
          </div>
        </div>
      </aside>
      <div className="lg:pl-60">
        <header className="sticky top-0 z-10 flex min-h-14 items-center justify-between border-b border-slate-200/80 bg-white/90 px-3 shadow-sm backdrop-blur sm:min-h-16 sm:px-4 md:px-8 dark:border-[#26365f]/80 dark:bg-[#080e20]/85 dark:shadow-[0_8px_32px_rgba(0,0,0,0.14)] print:hidden">
          <Link
            to="/"
            aria-label="ЕНОТ СЕРВИС — главная"
            className="flex min-w-0 shrink-0 items-center gap-1.5 text-base font-extrabold sm:gap-2 sm:text-lg lg:hidden"
          >
            <BrandLogo className="size-9 rounded-lg border border-slate-200 shadow-[0_0_18px_rgba(83,121,255,0.22)] sm:size-10 dark:border-[#304373]" />
            <span className="hidden min-[360px]:inline sm:hidden">ЕНОТ</span>
            <span className="hidden sm:inline lg:hidden">ЕНОТ СЕРВИС</span>
          </Link>
          <div className="hidden text-xs font-semibold tracking-[0.18em] text-slate-500 uppercase lg:block dark:text-[#91a5d6]">
            Сервис ремонта техники
          </div>
          <div className="flex items-center gap-1.5 sm:gap-3">
            <span className="hidden text-sm text-slate-600 sm:block dark:text-slate-300">
              {user.displayName}
            </span>
            <IncomingOrderNotifications />
            {user.role === "CUSTOMER" && <CustomerEventNotifications />}
            {hasPermission(user, "communications") && <RepairChatNotifications />}
            {hasPermission(user, "communications") && <SupportChatNotifications />}
          </div>
        </header>
        <MobileSectionNavigation
          active={active}
          groups={navigationGroups}
          helpLinks={helpNavigationLinks}
        />
        <main className="mx-auto max-w-7xl px-4 py-6 md:px-8 md:py-9">
          <div className="mb-5 flex justify-end print:hidden">
            <AppInstallButton />
          </div>
          {user.role === "CUSTOMER" && !user.phoneNumber ? <CustomerPhoneGate /> : children}
        </main>
      </div>
      {user.role === "ADMIN" && (
        <div className="fixed right-5 bottom-5 z-30 print:hidden">
          <AdminOrderCreate
            onCreated={() => queryClient.invalidateQueries({ queryKey: ["orders"] })}
            triggerAriaLabel="Создать заявку"
            trigger={
              <>
                <Plus size={18} aria-hidden="true" />
                <span>Создать заявку</span>
              </>
            }
            triggerClassName="inline-flex min-h-12 items-center gap-2 rounded-xl border border-cyan-200/50 bg-gradient-to-r from-[#102a4e] via-[#2855a8] to-[#57378e] px-4 text-sm font-semibold text-white shadow-[0_8px_32px_rgba(49,114,255,0.38)] transition hover:-translate-y-0.5 hover:shadow-[0_10px_38px_rgba(64,204,255,0.4)] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-cyan-300"
          />
        </div>
      )}
    </div>
  );
};

export const PageTitle = ({
  eyebrow,
  title,
  description,
  action,
}: {
  eyebrow?: string;
  title: string;
  description?: string;
  action?: ReactNode;
}) => (
  <div className="mb-7 flex flex-wrap items-end justify-between gap-4">
    <div>
      {eyebrow && (
        <p className="mb-2 text-sm font-bold tracking-[0.18em] text-blue-600 uppercase dark:text-[#77e7ff]">
          {eyebrow}
        </p>
      )}
      <h1 className="text-2xl font-semibold tracking-tight md:text-3xl">{title}</h1>
      {description && (
        <p className="mt-2 max-w-2xl text-sm leading-6 text-slate-500 dark:text-slate-400">
          {description}
        </p>
      )}
    </div>
    {action}
  </div>
);

export const SectionCard = ({
  children,
  className = "",
}: {
  children: ReactNode;
  className?: string;
}) => (
  <section
    className={`app-card rounded-2xl border border-slate-200 bg-white/95 p-5 shadow-sm dark:border-[#405b9c]/40 dark:bg-[#0c142b]/90 dark:shadow-[0_12px_36px_rgba(0,0,0,0.2),inset_0_1px_0_rgba(189,209,255,0.04)] dark:backdrop-blur-xl ${className}`}
    style={undefined}
  >
    {children}
  </section>
);
