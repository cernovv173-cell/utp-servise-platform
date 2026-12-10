import { createFileRoute } from "@tanstack/react-router";

import { CraftsWorkspace } from "@/features/crafts/crafts-workspace";

import { createPageHead } from "@/lib/seo";

export const Route = createFileRoute("/crafts")({
  component: CraftsWorkspace,
  head: () =>
    createPageHead({
      title: "Изделия ручной работы — ЕНОТ СЕРВИС",
      description: "Готовые изделия ручной работы и заказ изготовления в ЕНОТ СЕРВИС.",
      path: "/crafts",
      noindex: true,
    }),
});
