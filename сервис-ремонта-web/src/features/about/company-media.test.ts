import { describe, expect, it } from "vitest";

import { classifyCompanyMedia } from "@/features/about/company-media";

describe("company media", () => {
  it("recognizes images and videos by their extension", () => {
    expect(classifyCompanyMedia("https://cdn.example.com/photo.webp")).toEqual({
      kind: "image",
      label: "Фотография компании",
      url: "https://cdn.example.com/photo.webp",
    });
    expect(classifyCompanyMedia("https://cdn.example.com/tour.mp4")).toEqual({
      kind: "video",
      label: "Видео о компании",
      url: "https://cdn.example.com/tour.mp4",
    });
  });

  it("turns a channel link into a readable external link", () => {
    expect(classifyCompanyMedia("https://max.ru/channel_utp")).toEqual({
      kind: "link",
      label: "Канал MAX",
      url: "https://max.ru/channel_utp",
    });
  });

  it("falls back to the hostname for unknown sites and labels invalid urls", () => {
    expect(classifyCompanyMedia("https://example.com/company")).toEqual({
      kind: "link",
      label: "example.com",
      url: "https://example.com/company",
    });
    expect(classifyCompanyMedia("not a url", "Ссылка")).toEqual({
      kind: "link",
      label: "Ссылка",
      url: "not a url",
    });
  });
});
