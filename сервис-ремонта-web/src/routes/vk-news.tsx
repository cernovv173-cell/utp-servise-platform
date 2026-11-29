import { createFileRoute } from "@tanstack/react-router";
import { ArrowUpRight } from "lucide-react";

import { PageTitle, SectionCard } from "@/components/app-shell";
import { PublicSiteShell } from "@/components/public-site-shell";

import { VK_COMMUNITY_URL } from "@/features/public/vk-community";
import { VkNewsWidget } from "@/features/public/vk-news-widget";

import { createPageHead } from "@/lib/seo";

const VkNewsPage = () => (
  <PublicSiteShell>
    <section className="mx-auto max-w-7xl px-4 py-10 md:px-8 md:py-14">
      <PageTitle
        eyebrow="ЕНОТ СЕРВИС · ВКонтакте"
        title="Новости сообщества"
        description="Свежие публикации из нашего сообщества VK — об акциях, работе сервиса и полезных советах."
        action={
          <a
            href={VK_COMMUNITY_URL}
            target="_blank"
            rel="noopener noreferrer"
            className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl border border-blue-200 bg-blue-50 px-4 text-sm font-semibold text-blue-800 transition hover:bg-blue-100 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#0077ff] dark:border-[#405b9c] dark:bg-[#101a34] dark:text-cyan-200 dark:hover:bg-[#152449]"
          >
            Сообщество VK <ArrowUpRight size={16} aria-hidden="true" />
          </a>
        }
      />
      <SectionCard className="p-3 sm:p-4">
        <VkNewsWidget />
      </SectionCard>
      <p className="mt-4 max-w-3xl text-xs leading-5 text-slate-500 dark:text-slate-400">
        Лента загружается из VK. Если публикации не отображаются, откройте сообщество напрямую по
        кнопке выше.
      </p>
    </section>
  </PublicSiteShell>
);

export const Route = createFileRoute("/vk-news")({
  component: VkNewsPage,
  head: () =>
    createPageHead({
      title: "Новости ЕНОТ СЕРВИС во ВКонтакте",
      description: "Новости, объявления и полезные публикации сообщества ЕНОТ СЕРВИС в Пушкино.",
      path: "/vk-news",
    }),
});
