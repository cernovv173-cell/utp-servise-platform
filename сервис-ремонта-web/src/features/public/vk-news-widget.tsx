import { ArrowUpRight } from "lucide-react";

import { VK_COMMUNITY_URL, createVkCommunityWidgetUrl } from "@/features/public/vk-community";

export const VkNewsWidget = () => {
  const pageUrl =
    typeof window === "undefined"
      ? "https://xn----dtbhbq0ahshee.xn--p1ai/vk-news"
      : new URL("/vk-news", window.location.origin).toString();

  return (
    <div className="overflow-hidden rounded-2xl border border-slate-200 bg-white dark:border-[#304373] dark:bg-[#0c142b]">
      <iframe
        src={createVkCommunityWidgetUrl(pageUrl)}
        title="Новости сообщества ЕНОТ СЕРВИС во ВКонтакте"
        loading="lazy"
        referrerPolicy="strict-origin-when-cross-origin"
        className="h-[1000px] w-full border-0 bg-white"
      />
      <div className="border-t border-slate-200 px-4 py-3 dark:border-[#304373]">
        <a
          href={VK_COMMUNITY_URL}
          target="_blank"
          rel="noopener noreferrer"
          className="inline-flex min-h-10 items-center gap-2 text-sm font-semibold text-blue-700 hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#0077ff] dark:text-cyan-200"
        >
          Открыть сообщество и записи в VK <ArrowUpRight size={16} aria-hidden="true" />
        </a>
      </div>
    </div>
  );
};
