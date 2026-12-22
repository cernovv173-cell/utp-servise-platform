import { CheckCircle2 } from "lucide-react";

import type { ServicePage } from "@/features/services/service-pages-content";

export const ServiceWorkList = ({ page }: { page: ServicePage }) => (
  <ul className="grid gap-3 sm:grid-cols-2">
    {page.workItems.map((item) => (
      <li
        key={item.name}
        className="flex min-h-16 items-center gap-3 rounded-xl border border-slate-200 bg-white/90 px-4 py-3 text-sm font-medium text-slate-700 shadow-sm dark:border-[#405b9c]/40 dark:bg-[#0c142b]/90 dark:text-slate-200"
      >
        <CheckCircle2
          size={18}
          className="shrink-0 text-blue-600 dark:text-cyan-300"
          aria-hidden="true"
        />
        {item.name}
      </li>
    ))}
  </ul>
);
