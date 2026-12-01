import type { SeasonalSeason } from "@/lib/api";

import { SeasonalMotionLayer } from "./seasonal-motion-layer";

export const SeasonalMotionPreview = ({ season }: { season: SeasonalSeason }) => (
  <div className="relative isolate mt-4 h-16 overflow-hidden rounded-xl border border-slate-200/80 bg-slate-100/80 dark:border-[#26365f] dark:bg-[#101a33]">
    <SeasonalMotionLayer season={season} density="preview" />
    <span className="sr-only">Пример сезонной анимации: {season}</span>
  </div>
);
