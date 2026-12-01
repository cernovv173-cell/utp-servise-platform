import { Flower2, Leaf, Snowflake } from "lucide-react";
import type { CSSProperties } from "react";

import type { SeasonalSeasonChoice } from "@/lib/api";

import { type SeasonalMotionDensity, getSeasonalMotionParticleCount } from "./seasonal-motion";
import { useAutumnRain } from "./use-autumn-rain";

const seasonalPositions = Array.from({ length: 24 }, (_, index) => ({
  left: `${(index * 43 + 7) % 96}%`,
  delay: -((index * 11) % 23),
  duration: 14 + ((index * 7) % 13),
}));

const glintPositions = [
  { left: "12%", top: "14%", size: 150, delay: 0 },
  { left: "70%", top: "36%", size: 118, delay: -1.6 },
  { left: "44%", top: "72%", size: 132, delay: -3.1 },
  { left: "86%", top: "8%", size: 92, delay: -2.3 },
  { left: "28%", top: "48%", size: 108, delay: -4.1 },
];

const AutumnRain = ({ density }: { density: SeasonalMotionDensity }) => {
  const preview = density === "preview";
  const scheduledRain = useAutumnRain(!preview);

  if (!preview && !scheduledRain) return null;

  const dropCount = preview ? 4 : density === "home" ? 28 : 16;

  return (
    <div className="absolute inset-0 overflow-hidden">
      {Array.from({ length: dropCount }, (_, index) => (
        <span
          key={`rain-${index}`}
          className="seasonal-rain-drop absolute -top-7 block"
          style={{
            left: `${(index * 37 + 3) % 100}%`,
            animationDuration: `${1_300 + (index % 8) * 170}ms`,
            animationDelay: `${-((index % 9) * 90)}ms`,
          }}
        />
      ))}
    </div>
  );
};

export const SeasonalMotionLayer = ({
  season,
  density,
  className = "",
}: {
  season: SeasonalSeasonChoice;
  density: SeasonalMotionDensity;
  className?: string;
}) => {
  const count = season === "NONE" ? 0 : getSeasonalMotionParticleCount(season, density);

  if (season === "NONE") return null;

  const particles = seasonalPositions.slice(0, count);
  const preview = density === "preview";

  return (
    <div
      aria-hidden="true"
      className={`seasonal-motion seasonal-motion--${density} pointer-events-none absolute inset-0 overflow-hidden ${className}`}
    >
      {season === "SPRING" &&
        particles.map((position, index) => (
          <Flower2
            key={`petal-${index}`}
            size={preview ? 12 + (index % 2) * 3 : density === "home" ? 18 : 15}
            className={`seasonal-petal-drift seasonal-spring-color-${index % 5} absolute drop-shadow-sm`}
            style={
              {
                left: position.left,
                animationDelay: `${position.delay}s`,
                animationDuration: `${position.duration}s`,
              } as CSSProperties
            }
          />
        ))}

      {season === "SUMMER" && (
        <>
          {!preview && (
            <div className="seasonal-sunbeam absolute top-0 right-[-12%] h-[65vh] w-64 bg-gradient-to-b from-[var(--season-glow)] to-transparent blur-3xl" />
          )}
          {glintPositions.slice(0, count).map((position, index) => {
            const size = preview
              ? 48 + index * 8
              : density === "home"
                ? position.size + 35
                : position.size;

            return (
              <div
                key={`glint-${index}`}
                className={`seasonal-sun-glint seasonal-sun-glint-${["one", "two", "three"][index % 3]} absolute rounded-full`}
                style={{
                  left: position.left,
                  top: position.top,
                  width: `${size}px`,
                  height: `${size}px`,
                  animationDelay: `${position.delay}s`,
                }}
              />
            );
          })}
        </>
      )}

      {season === "AUTUMN" && (
        <>
          {particles.map((position, index) => (
            <Leaf
              key={`leaf-${index}`}
              size={preview ? 12 + (index % 2) * 2 : density === "home" ? 19 : 16}
              className="seasonal-leaf-fall absolute text-orange-300"
              style={{
                left: position.left,
                animationDelay: `${position.delay}s`,
                animationDuration: `${position.duration + 1}s`,
              }}
            />
          ))}
          <AutumnRain density={density} />
        </>
      )}

      {season === "WINTER" &&
        preview &&
        particles.map((position, index) => (
          <Snowflake
            key={`snow-preview-${index}`}
            size={12 + (index % 2) * 3}
            className="seasonal-preview-snow absolute text-sky-100"
            style={{
              left: position.left,
              animationDelay: `${position.delay}s`,
              animationDuration: `${4 + (index % 3)}s`,
            }}
          />
        ))}
    </div>
  );
};
