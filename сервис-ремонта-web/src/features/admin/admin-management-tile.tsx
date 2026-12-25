import { Link } from "@tanstack/react-router";
import type { LucideIcon } from "lucide-react";

import { SectionCard } from "@/components/app-shell";

export type AdminManagementRoute =
  | "/admin/overview"
  | "/admin/analytics"
  | "/admin/schedule"
  | "/admin/customers"
  | "/admin/procurement"
  | "/admin/shop-orders"
  | "/advertising"
  | "/admin/apk"
  | "/admin/web-uchet"
  | "/admin/web-uchet-files"
  | "/admin/offers"
  | "/admin/staff"
  | "/admin/loyalty"
  | "/admin/company"
  | "/admin/seasonal"
  | "/admin/feedback"
  | "/admin/salary-reports"
  | "/news";

export const AdminManagementTile = ({
  to,
  title,
  description,
  icon: Icon,
}: {
  to: AdminManagementRoute;
  title: string;
  description: string;
  icon: LucideIcon;
}) => (
  <Link
    to={to}
    className="group block aspect-square h-full w-full rounded-2xl focus-visible:ring-2 focus-visible:ring-blue-500 focus-visible:outline-none"
  >
    <SectionCard className="flex h-full w-full flex-col items-start justify-between !p-3 transition group-hover:-translate-y-0.5 group-hover:shadow-md sm:!p-4">
      <span className="grid size-14 place-items-center rounded-2xl bg-blue-50 text-blue-700 sm:size-16 sm:rounded-3xl dark:bg-[#17264b] dark:text-cyan-200">
        <Icon size={34} aria-hidden="true" />
      </span>
      <span className="flex w-full min-w-0 flex-1 flex-col justify-end">
        <span className="line-clamp-2 block text-sm leading-5 font-semibold group-hover:text-blue-700 sm:text-base dark:group-hover:text-cyan-200">
          {title}
        </span>
        <span className="mt-1 line-clamp-2 block text-[11px] leading-4 text-slate-500 sm:text-xs dark:text-slate-400">
          {description}
        </span>
      </span>
    </SectionCard>
  </Link>
);
