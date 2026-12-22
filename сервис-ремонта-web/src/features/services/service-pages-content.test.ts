import { describe, expect, it } from "vitest";

import { servicePages } from "./service-pages-content";

describe("service page content", () => {
  it("covers the four currently offered services with unique paths", () => {
    expect(servicePages).toHaveLength(4);
    expect(new Set(servicePages.map((page) => page.slug)).size).toBe(servicePages.length);
    expect(new Set(servicePages.map((page) => page.path)).size).toBe(servicePages.length);
    expect(new Set(servicePages.map((page) => page.metaTitle)).size).toBe(servicePages.length);
  });

  it("provides search metadata and a city mention for every page", () => {
    for (const page of servicePages) {
      expect(page.metaTitle.length).toBeGreaterThan(20);
      expect(page.metaDescription.length).toBeGreaterThan(80);
      expect(`${page.metaTitle} ${page.metaDescription}`).toContain("Пушкино");
      expect(page.heading.length).toBeGreaterThan(10);
      expect(page.intro.length).toBeGreaterThan(60);
    }
  });

  it("provides possible work descriptions, steps and FAQ for every page", () => {
    for (const page of servicePages) {
      expect(page.workItems.length).toBeGreaterThan(0);
      expect(page.workNotice.length).toBeGreaterThan(40);
      expect(page.steps.length).toBeGreaterThanOrEqual(3);
      expect(page.faq.length).toBeGreaterThanOrEqual(3);
      expect(page.includes.length).toBeGreaterThanOrEqual(4);

      const publicCopy = [
        page.metaTitle,
        page.metaDescription,
        page.heading,
        page.intro,
        ...page.facts,
        ...page.includes.flatMap(({ title, text }) => [title, text]),
        ...page.workItems.map(({ name }) => name),
        page.workNotice,
        ...page.steps.flatMap(({ title, text }) => [title, text]),
        ...page.faq.flatMap(({ question, answer }) => [question, answer]),
      ].join(" ");
      expect(publicCopy).not.toMatch(/₽|\bруб(?:\.|лей|ля)?\b/iu);
    }
  });
});
