import { createFileRoute } from "@tanstack/react-router";
import { z } from "zod";

import type { ServiceCatalogFilter } from "@/features/services/service-catalog-model";
import { ServicesIndexPage } from "@/features/services/services-index-page";

import { createPageHead } from "@/lib/seo";

const ServicesIndexRoute = () => {
  const search = Route.useSearch();
  const navigate = Route.useNavigate();

  return (
    <ServicesIndexPage
      filter={search.filter ?? "ALL"}
      searchTerm={search.q ?? ""}
      onFilterChange={(filter: ServiceCatalogFilter) => {
        void navigate({
          search: (previous) => ({
            ...previous,
            filter: filter === "ALL" ? undefined : filter,
          }),
          replace: true,
        });
      }}
      onSearchChange={(q) => {
        void navigate({
          search: (previous) => ({ ...previous, q: q || undefined }),
          replace: true,
        });
      }}
    />
  );
};

export const Route = createFileRoute("/uslugi/")({
  validateSearch: z.object({
    filter: z.enum(["ALL", "COMPUTER", "LAPTOP", "MONOBLOCK", "SOFTWARE"]).optional(),
    q: z.string().optional(),
  }),
  component: ServicesIndexRoute,
  head: () =>
    createPageHead({
      title: "Услуги сервисного центра в Пушкино — полный прайс и запись | ЕНОТ СЕРВИС",
      description:
        "Полный список услуг по ремонту компьютеров, ноутбуков и моноблоков в Пушкино. Актуальные цены из действующего прайса и запись в сервис.",
      path: "/uslugi",
    }),
});
