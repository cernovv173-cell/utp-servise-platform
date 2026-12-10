import { useEffect } from "react";

/**
 * Marks a client-rendered screen as non-indexable and gives it a meaningful title.
 * Removes the runtime tag on unmount so public routes are not affected.
 */
export const useNoindex = (title: string) => {
  useEffect(() => {
    const previousTitle = document.title;
    document.title = title;

    const existingRobots = document.head.querySelector('meta[name="robots"]');
    const shouldAddMeta = !existingRobots?.getAttribute("content")?.includes("noindex");

    const meta = shouldAddMeta ? document.createElement("meta") : null;
    if (meta) {
      meta.name = "robots";
      meta.content = "noindex, nofollow";
      meta.dataset.runtimeNoindex = "true";
      document.head.appendChild(meta);
    }

    return () => {
      meta?.remove();
      document.title = previousTitle;
    };
  }, [title]);
};
