import {
  Building2,
  Calculator,
  FileSpreadsheet,
  FileText,
  Gift,
  type LucideIcon,
  MessageSquareText,
  Palette,
  Smartphone,
  Tag,
  UserCog,
} from "lucide-react";

import { useAuth } from "@/features/auth/auth-context";
import { hasPermission, isFullAdministrator } from "@/features/auth/staff-access";

import type { StaffPermission } from "@/lib/api";

import { type AdminManagementRoute, AdminManagementTile } from "./admin-management-tile";

const adminTools: Array<{
  to: AdminManagementRoute;
  title: string;
  description: string;
  icon: LucideIcon;
  permission?: StaffPermission;
  fullAdminOnly?: boolean;
}> = [
  {
    to: "/admin/apk",
    title: "Приложение (APK)",
    description: "Android-версия и уведомления клиентов",
    icon: Smartphone,
    fullAdminOnly: true,
  },
  {
    to: "/admin/web-uchet",
    title: "Жизнь самурая",
    description: "Клиенты, проекты, работа, оплаты и денежный календарь",
    icon: Calculator,
    fullAdminOnly: true,
  },
  {
    to: "/admin/web-uchet-files",
    title: "APK и копии «Жизнь самурая»",
    description: "Установка приложения и резервные копии",
    icon: Smartphone,
    fullAdminOnly: true,
  },
  {
    to: "/admin/offers",
    title: "Предложения клиентам",
    description: "Акции, розыгрыши и результаты",
    icon: Tag,
    permission: "content",
  },
  {
    to: "/news",
    title: "Новости и примеры работ",
    description: "Публикации сервиса и истории выполненных работ",
    icon: FileText,
    permission: "content",
  },
  {
    to: "/admin/staff",
    title: "Сотрудники",
    description: "Список сотрудников и учётные записи",
    icon: UserCog,
    permission: "staff_management",
  },
  {
    to: "/admin/loyalty",
    title: "Бонусы клиентов",
    description: "Балансы и последние начисления",
    icon: Gift,
    permission: "customers",
  },
  {
    to: "/admin/company",
    title: "О компании",
    description: "Раздел «О компании» на сайте",
    icon: Building2,
    permission: "company_settings",
  },
  {
    to: "/admin/seasonal",
    title: "Сезонное оформление",
    description: "Весна, лето, осень или зима на сайте и в приложении",
    icon: Palette,
    permission: "company_settings",
  },
  {
    to: "/admin/feedback",
    title: "Жалобы и предложения",
    description: "Входящие сообщения клиентов и их статусы",
    icon: MessageSquareText,
    permission: "communications",
  },
  {
    to: "/admin/salary-reports",
    title: "Отчёты по зарплате",
    description: "Ежемесячные начисления мастерам в XLSX",
    icon: FileSpreadsheet,
    permission: "reports",
  },
];

export const AdminToolLinks = () => {
  const { user } = useAuth();
  const availableTools = adminTools.filter(({ permission, fullAdminOnly }) =>
    fullAdminOnly
      ? isFullAdministrator(user)
      : permission
        ? hasPermission(user, permission)
        : false,
  );
  if (availableTools.length === 0) return null;

  return (
    <section aria-labelledby="admin-tools-title">
      <div className="mb-3">
        <h2 id="admin-tools-title" className="text-lg font-semibold">
          Служебные инструменты
        </h2>
        <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
          Здесь показаны инструменты, разрешённые этому сотруднику.
        </p>
      </div>
      <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 xl:grid-cols-4">
        {availableTools.map(({ to, title, description, icon }) => (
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
