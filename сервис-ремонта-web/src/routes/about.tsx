import { useQuery } from "@tanstack/react-query";
import { createFileRoute } from "@tanstack/react-router";

import { AppShell } from "@/components/app-shell";
import { PublicSiteShell } from "@/components/public-site-shell";

import { AboutPageContent } from "@/features/about/about-page-content";
import { useAuth } from "@/features/auth/auth-context";
import { CUSTOMER_CATALOG_VISIBILITY_QUERY_KEY } from "@/features/catalog/catalog-visibility";

import { getCatalogVisibility, getCompany } from "@/lib/api";
import { createPageHead } from "@/lib/seo";

const AboutPage = () => {
  const { ready, user } = useAuth();
  const query = useQuery({ queryKey: ["company"], queryFn: ({ signal }) => getCompany(signal) });
  const catalogVisibilityQuery = useQuery({
    queryKey: CUSTOMER_CATALOG_VISIBILITY_QUERY_KEY,
    queryFn: ({ signal }) => getCatalogVisibility(signal),
  });

  const content = (
    <AboutPageContent
      company={query.data?.company}
      isLoading={query.isLoading}
      isError={query.isError}
      onRetry={() => {
        void query.refetch();
      }}
      servicesVisible={catalogVisibilityQuery.data?.servicesVisible !== false}
    />
  );

  if (!ready) {
    return (
      <div className="grid min-h-dvh place-items-center text-base font-medium text-slate-500">
        Загружаем…
      </div>
    );
  }

  return user ? (
    <AppShell active="/about">{content}</AppShell>
  ) : (
    <PublicSiteShell>
      <div className="mx-auto max-w-7xl px-4 py-8 md:px-8 md:py-12">{content}</div>
    </PublicSiteShell>
  );
};

export const Route = createFileRoute("/about")({
  component: AboutPage,
  head: () =>
    createPageHead({
      title: "О сервисном центре ЕНОТ СЕРВИС в Пушкино",
      description:
        "Сервисный центр в Пушкино с 2008 года: ремонт компьютеров и ноутбуков, обслуживание частных клиентов и организаций, гарантия и документы.",
      path: "/about",
    }),
});
