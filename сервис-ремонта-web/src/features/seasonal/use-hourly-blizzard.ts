import { useEffect, useState } from "react";

import { isBlizzardScheduledAt, millisecondsUntilNextMinute } from "./hourly-blizzard";

export const useHourlyBlizzard = (): boolean => {
  const [isActive, setIsActive] = useState(() => isBlizzardScheduledAt(new Date()));

  useEffect(() => {
    let timer: number | undefined;

    const updateSchedule = () => {
      if (timer !== undefined) window.clearTimeout(timer);

      const now = new Date();
      setIsActive(isBlizzardScheduledAt(now));
      timer = window.setTimeout(updateSchedule, millisecondsUntilNextMinute(now));
    };

    document.addEventListener("visibilitychange", updateSchedule);
    updateSchedule();

    return () => {
      if (timer !== undefined) window.clearTimeout(timer);
      document.removeEventListener("visibilitychange", updateSchedule);
    };
  }, []);

  return isActive;
};
