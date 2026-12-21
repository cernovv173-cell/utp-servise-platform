import { Link } from "@tanstack/react-router";
import { ArrowRight, ArrowUpRight } from "lucide-react";

import { BrandLogo } from "@/components/brand-logo";

import { VK_COMMUNITY_URL } from "@/features/public/vk-community";

export const VkCommunityCard = ({ natural = false }: { natural?: boolean }) => (
  <section className="mx-auto max-w-7xl px-4 py-5 md:px-8" aria-labelledby="vk-community-title">
    <div
      className={`grid items-center gap-5 border p-5 sm:grid-cols-[auto_1fr_auto] sm:p-7 ${natural ? "rounded-xl border-slate-200 bg-white" : "rounded-[2rem] border-blue-200/80 bg-gradient-to-br from-white via-blue-50 to-cyan-50 shadow-sm dark:border-[#405b9c]/45 dark:from-[#101a34] dark:via-[#111e3a] dark:to-[#0d2b43]"}`}
    >
      <div className="relative">
        <BrandLogo
          className={`size-16 border border-white/80 dark:border-[#304373] ${natural ? "rounded-xl" : "rounded-2xl shadow-lg"}`}
        />
        <span className="absolute -right-2 -bottom-2 rounded-lg border-2 border-white bg-[#0077ff] px-1.5 py-0.5 text-[10px] font-extrabold tracking-wide text-white dark:border-[#101a34]">
          VK
        </span>
      </div>
      <div>
        <p className="text-sm font-bold tracking-[0.18em] text-blue-700 uppercase dark:text-cyan-300">
          ЕНОТ СЕРВИС · ВКонтакте
        </p>
        <h2 id="vk-community-title" className="mt-1 text-xl font-semibold tracking-tight">
          Новости и жизнь сервиса
        </h2>
        <p className="mt-2 max-w-2xl text-sm leading-6 text-slate-600 dark:text-slate-300">
          Загляните в наше сообщество: там публикуются новости сервиса и объявления.
        </p>
      </div>
      <div className="flex flex-col items-stretch gap-2 sm:items-end">
        <Link
          to="/vk-news"
          className={`inline-flex min-h-12 items-center justify-center gap-2 px-5 font-semibold text-white transition hover:bg-[#0065db] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#0077ff] ${natural ? "rounded-md bg-blue-700 hover:bg-blue-800" : "rounded-xl bg-[#0077ff] shadow-sm"}`}
        >
          Смотреть новости <ArrowRight size={17} aria-hidden="true" />
        </Link>
        <a
          href={VK_COMMUNITY_URL}
          target="_blank"
          rel="noopener noreferrer"
          aria-label="Открыть сообщество ЕНОТ СЕРВИС во ВКонтакте в новой вкладке"
          className={`inline-flex min-h-10 items-center justify-center gap-2 px-3 text-sm font-semibold text-blue-700 transition hover:bg-blue-100/70 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#0077ff] dark:text-cyan-200 dark:hover:bg-white/5 ${natural ? "rounded-md" : "rounded-xl"}`}
        >
          Открыть VK <ArrowUpRight size={16} aria-hidden="true" />
        </a>
      </div>
    </div>
  </section>
);
