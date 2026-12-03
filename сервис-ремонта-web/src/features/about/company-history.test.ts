import { describe, expect, it } from "vitest";

import { extractCompanyHighlights, parseCompanyHistory } from "@/features/about/company-history";

describe("company history", () => {
  it("splits paragraphs, an achievement heading and bullet items", () => {
    const blocks = parseCompanyHistory(
      "Первый абзац о компании.\n\nНаши достижения в цифрах:\n• Первое достижение.\n• Второе достижение.\n\nПоследний абзац.",
    );

    expect(blocks).toEqual([
      { kind: "paragraph", text: "Первый абзац о компании." },
      { kind: "heading", text: "Наши достижения в цифрах:" },
      {
        kind: "list",
        items: ["Первое достижение.", "Второе достижение."],
      },
      { kind: "paragraph", text: "Последний абзац." },
    ]);
  });

  it("turns inline bullets into a list", () => {
    const blocks = parseCompanyHistory(
      "Наши достижения: • Более 10 000 ремонтов. • Около 4 000 ремонтов для бизнеса.",
    );

    expect(blocks).toEqual([
      { kind: "heading", text: "Наши достижения:" },
      {
        kind: "list",
        items: ["Более 10 000 ремонтов.", "Около 4 000 ремонтов для бизнеса."],
      },
    ]);
  });

  it("returns no blocks for empty content", () => {
    expect(parseCompanyHistory("")).toEqual([]);
    expect(parseCompanyHistory("   \n\n ")).toEqual([]);
  });

  it("extracts the founding year, experience and project counts", () => {
    const highlights = extractCompanyHighlights(
      "Мы начали работу в 2008 году. Более 10 000 успешных ремонтов. Около 4 000 ремонтов для юридических лиц.",
      2026,
    );

    expect(highlights).toEqual([
      { label: "на рынке", value: "18 лет" },
      { label: "выполненных работ", value: "10 000+" },
      { label: "для бизнеса", value: "4 000" },
      { label: "год основания", value: "2008" },
    ]);
  });
});
