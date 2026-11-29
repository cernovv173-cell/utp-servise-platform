import { describe, expect, it } from "vitest";

import { createVkCommunityWidgetUrl } from "@/features/public/vk-community";

describe("VK community widget URL", () => {
  it("loads the live community feed for the public news page", () => {
    const pageUrl = "https://example.test/vk-news";
    const widgetUrl = new URL(createVkCommunityWidgetUrl(pageUrl));

    expect(widgetUrl.origin).toBe("https://vk.ru");
    expect(widgetUrl.pathname).toBe("/widget_community.php");
    expect(widgetUrl.searchParams.get("gid")).toBe("174589022");
    expect(widgetUrl.searchParams.get("mode")).toBe("4");
    expect(widgetUrl.searchParams.get("width")).toBe("100%");
    expect(widgetUrl.searchParams.get("url")).toBe(pageUrl);
  });
});
