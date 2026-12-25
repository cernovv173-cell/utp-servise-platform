import { Link, useRouterState } from "@tanstack/react-router";
import {
  BriefcaseBusiness,
  CalendarDays,
  CircleDollarSign,
  MoreHorizontal,
  UsersRound,
} from "lucide-react";

const navigation = [
  { to: "/admin/web-uchet", label: "Сегодня", icon: CalendarDays, exact: true },
  { to: "/admin/web-uchet/projects", label: "Проекты", icon: BriefcaseBusiness },
  { to: "/admin/web-uchet/clients", label: "Клиенты", icon: UsersRound },
  { to: "/admin/web-uchet/money", label: "Деньги", icon: CircleDollarSign },
  { to: "/admin/web-uchet-files", label: "Ещё", icon: MoreHorizontal },
] as const;

export const SamuraiWorkspaceNavigation = () => {
  const pathname = useRouterState({ select: (state) => state.location.pathname });
  return (
    <nav
      aria-label="Разделы «Жизнь самурая»"
      className="mb-5 overflow-x-auto rounded-2xl border border-[#e8dece] bg-[#fffaf1] p-1.5 shadow-sm dark:border-[#4b3d37] dark:bg-[#211d1b]"
    >
      <div className="flex min-w-max gap-1">
        {navigation.map((item) => {
          const { to, label, icon: Icon } = item;
          const active = "exact" in item && item.exact ? pathname === to : pathname.startsWith(to);
          return (
            <Link
              key={to}
              to={to}
              className={`inline-flex min-h-10 items-center gap-2 rounded-xl px-3.5 text-sm font-semibold transition ${active ? "bg-[#a83c31] text-white shadow-sm" : "text-[#665d54] hover:bg-[#f3eadb] hover:text-[#332b25] dark:text-[#c8beb0] dark:hover:bg-[#342c28] dark:hover:text-white"}`}
            >
              <Icon size={16} aria-hidden="true" />
              {label}
            </Link>
          );
        })}
      </div>
    </nav>
  );
};

export const SamuraiWorkspaceBoundaryNote = () => (
  <aside className="rounded-2xl border border-[#ead9b6] bg-[#fff5dd] px-4 py-3 text-sm leading-6 text-[#6c542d] dark:border-[#5d4b30] dark:bg-[#2e281d] dark:text-[#e2c98f]">
    <strong>Личная веб-версия.</strong> Пароли REG.RU, проверки сайтов и файлы здесь не ведутся.
    Дополнительные контакты, которые вы отдельно добавите на сайте, останутся только в веб-версии;
    локальные контакты телефона сюда не переносятся. Прежняя ограниченная синхронизация карточек
    остаётся без изменений.
  </aside>
);

export const SamuraiWorkspaceEmptyState = ({
  title,
  description,
}: {
  title: string;
  description: string;
}) => (
  <div className="rounded-2xl border border-dashed border-[#ded1be] bg-[#fffdf8] px-5 py-8 text-center dark:border-[#4a4038] dark:bg-[#211e1b]">
    <p className="font-semibold text-[#362e27] dark:text-[#f4ead7]">{title}</p>
    <p className="mx-auto mt-2 max-w-lg text-sm leading-6 text-[#786d62] dark:text-[#c0b5a6]">
      {description}
    </p>
  </div>
);
