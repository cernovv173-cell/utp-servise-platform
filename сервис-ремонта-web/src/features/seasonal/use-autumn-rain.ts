import { useEffect, useState } from "react";

import { AUTUMN_RAIN_POLL_INTERVAL_MS, isAutumnRainActiveAtElapsedTime } from "./seasonal-motion";

export const useAutumnRain = (enabled: boolean) => {
  const [isRaining, setIsRaining] = useState(false);

  useEffect(() => {
    if (!enabled) return;

    const activatedAt = Date.now();
    const intervalId = window.setInterval(() => {
      setIsRaining(isAutumnRainActiveAtElapsedTime(Date.now() - activatedAt));
    }, AUTUMN_RAIN_POLL_INTERVAL_MS);
    return () => window.clearInterval(intervalId);
  }, [enabled]);

  return enabled && isRaining;
};
