import {
  Activity,
  CalendarDays,
  ChartNoAxesColumnIncreasing,
  type LucideIcon,
  Megaphone,
  Package,
  ShoppingBag,
  Users,
} from "lucide-react";

import { useAuth } from "@/features/auth/auth-context";
import { hasPermission } from "@/features/auth/staff-access";

import { type AdminManagementRoute, AdminManagementTile } from "./admin-management-tile";

const managementSections: Array<{
  to: AdminManagementRoute;
  title: string;
  description: string;
  icon: LucideIcon;
  permission: "customers" | "inventory" | "shop_orders" | "content" | "reports";
}> = [
  {
    to: "/admin/overview",
    title: "Обзор",
    description: "Сроки, нагрузка и итоги ремонта",
    icon: ChartNoAxesColumnIncreasing,
    permission: "reports",
  },
  {
    to: "/admin/analytics",
    title: "Аналитика",
    description: "Входы, регистрации и скачивания приложения",
    icon: Activity,
    permission: "reports",
  },
  {
    to: "/admin/schedule",
    title: "Расписание",
    description: "Заявки по времени и загрузка мастеров",
    icon: CalendarDays,
    permission: "reports",
  },
  {
    to: "/admin/customers",
    title: "Клиенты",
    description: "Поиск и управление клиентскими данными",
    icon: Users,
    permission: "customers",
  },
  {
    to: "/admin/procurement",
    title: "Склад",
    description: "Остатки, запчасти и список пополнения",
    icon: Package,
    permission: "inventory",
  },
  {
    to: "/admin/shop-orders",
    title: "Магазин",
    description: "Заказы товаров и выдача покупателям",
    icon: ShoppingBag,
    permission: "shop_orders",
  },
  {
    to: "/advertising",
    title: "Реклама",
    description: "Баннеры и промо-размещения",
    icon: Megaphone,
    permission: "content",
  },
];

export const AdminSectionLinks = () => {
  const { user } = useAuth();
  const availableSections = managementSections.filter(({ permission }) =>
    hasPermission(user, permission),
  );
  if (availableSections.length === 0) return null;

  return (
    <section aria-labelledby="admin-sections-title">
      <div className="mb-3">
        <h2 id="admin-sections-title" className="text-lg font-semibold">
          Разделы управления
        </h2>
        <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
          Показаны разделы, доступные по назначенным правам.
        </p>
      </div>
      <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 xl:grid-cols-4">
        {availableSections.map(({ to, title, description, icon }) => (
          <AdminManagementTile
            key={to}
            to={to}
            title={title}
            description={description}
            icon={icon}
          />
        ))}
      </div>
    </section>
  );
};
