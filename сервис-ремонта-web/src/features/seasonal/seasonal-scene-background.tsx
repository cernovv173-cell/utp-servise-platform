import { useRouterState } from "@tanstack/react-router";
import type { CSSProperties } from "react";

import type { SeasonalSeasonChoice } from "@/lib/api";

import { SeasonalMotionLayer } from "./seasonal-motion-layer";
import { useHourlyBlizzard } from "./use-hourly-blizzard";

const backgroundImageBySeason: Record<Exclude<SeasonalSeasonChoice, "NONE">, string> = {
  SPRING: "/images/seasonal-brand-spring.webp",
  SUMMER: "/images/seasonal-brand-summer.webp",
  AUTUMN: "/images/seasonal-brand-autumn.webp",
  WINTER: "/images/seasonal-brand-winter.webp",
};

const snowflakes = Array.from({ length: 100 }, (_, index) => ({
  left: `${(index * 47 + 11) % 100}%`,
  delay: -((index * 13) % 24),
  duration: 14 + ((index * 7) % 14),
  size: 2 + ((index * 17) % 4),
  drift: 12 + ((index * 19) % 48),
  opacity: 0.22 + ((index * 23) % 34) / 100,
}));

const blizzardFlakes = Array.from({ length: 48 }, (_, index) => ({
  left: `${(index * 31 + 7) % 100}%`,
  delay: -((index * 7) % 10),
  duration: 2.2 + ((index * 11) % 14) / 10,
  size: 2 + ((index * 23) % 6),
  drift: 70 + ((index * 29) % 120),
  opacity: 0.3 + ((index * 17) % 38) / 100,
}));

type Snowflake = (typeof snowflakes)[number];

const SnowfallFlake = ({ flake, blizzard = false }: { flake: Snowflake; blizzard?: boolean }) => (
  <span
    className={`seasonal-snowflake absolute -top-3 block rounded-full ${
      blizzard ? "seasonal-blizzard-flake seasonal-blizzard-only" : "seasonal-snow-fall"
    }`}
    style={
      {
        left: flake.left,
        width: `${flake.size}px`,
        height: `${flake.size}px`,
        opacity: flake.opacity,
        animationDelay: `${flake.delay}s`,
        animationDuration: `${flake.duration}s`,
        "--snow-drift": `${flake.drift}px`,
      } as CSSProperties
    }
  />
);

const WinterSnowfall = () => {
  const blizzardActive = useHourlyBlizzard();

  return (
    <div
      className="absolute inset-0 overflow-hidden"
      data-blizzard-active={blizzardActive ? "true" : "false"}
    >
      {snowflakes.map((flake, index) => (
        <SnowfallFlake key={`snow-${index}`} flake={flake} />
      ))}
      {blizzardActive &&
        blizzardFlakes.map((flake, index) => (
          <SnowfallFlake key={`blizzard-${index}`} flake={flake} blizzard />
        ))}
    </div>
  );
};

export const SeasonalSceneBackground = ({ season }: { season: SeasonalSeasonChoice }) => {
  const isHomePage = useRouterState({ select: (state) => state.location.pathname === "/" });

  if (season === "NONE") return null;

  return (
    <div aria-hidden="true" className="pointer-events-none fixed inset-0 z-0 overflow-hidden">
      {season !== "WINTER" && (
        <SeasonalMotionLayer season={season} density={isHomePage ? "home" : "ambient"} />
      )}
      <img
        src={backgroundImageBySeason[season]}
        alt=""
        aria-hidden="true"
        loading="eager"
        decoding="async"
        className="seasonal-scene-art absolute inset-0 size-full transition-opacity duration-700"
      />
      {season === "WINTER" && <WinterSnowfall />}
    </div>
  );
};
