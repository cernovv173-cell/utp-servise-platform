export type CompanyHistoryBlock =
  | { kind: "heading"; text: string }
  | { kind: "list"; items: string[] }
  | { kind: "paragraph"; text: string };

export type CompanyHighlight = { label: string; value: string };

const BULLET_PREFIX = /^[•*\-–—]\s*/u;

const normalizeHistory = (raw: string) =>
  raw
    .replace(/\r\n?/gu, "\n")
    .replace(/[ \t]+[•][ \t]+/gu, "\n• ")
    .trim();

export const parseCompanyHistory = (raw: string): CompanyHistoryBlock[] => {
  const normalized = normalizeHistory(raw);
  if (!normalized) return [];

  const blocks: CompanyHistoryBlock[] = [];

  for (const chunk of normalized.split(/\n\s*\n/u)) {
    const lines = chunk
      .split("\n")
      .map((line) => line.trim())
      .filter(Boolean);
    let paragraph: string[] = [];
    let list: string[] = [];

    const flushParagraph = () => {
      if (paragraph.length === 0) return;
      blocks.push({ kind: "paragraph", text: paragraph.join(" ") });
      paragraph = [];
    };
    const flushList = () => {
      if (list.length === 0) return;
      blocks.push({ kind: "list", items: [...list] });
      list = [];
    };

    lines.forEach((line, index) => {
      if (BULLET_PREFIX.test(line)) {
        flushParagraph();
        list.push(line.replace(BULLET_PREFIX, "").trim());
        return;
      }

      const nextIsBullet = index + 1 < lines.length && BULLET_PREFIX.test(lines[index + 1]);
      if (line.endsWith(":") && line.length <= 80 && nextIsBullet) {
        flushParagraph();
        flushList();
        blocks.push({ kind: "heading", text: line });
        return;
      }

      flushList();
      paragraph.push(line);
    });

    flushParagraph();
    flushList();
  }

  return blocks;
};

const parseCount = (value: string) => Number(value.replace(/\D/gu, ""));
const formatCount = (value: number) =>
  new Intl.NumberFormat("ru-RU").format(value).replace(/\u00a0/gu, " ");

const pluralYears = (years: number) => {
  const lastDigit = years % 10;
  const lastTwoDigits = years % 100;
  if (lastDigit === 1 && lastTwoDigits !== 11) return "год";
  if (lastDigit >= 2 && lastDigit <= 4 && (lastTwoDigits < 12 || lastTwoDigits > 14)) {
    return "года";
  }
  return "лет";
};

export const extractCompanyHighlights = (
  raw: string,
  currentYear = new Date().getFullYear(),
): CompanyHighlight[] => {
  const highlights: CompanyHighlight[] = [];
  const foundedYear = raw.match(/\b(?:19|20)\d{2}\b/u)?.[0];

  if (foundedYear) {
    const years = currentYear - Number(foundedYear);
    if (years > 0) {
      highlights.push({
        label: "на рынке",
        value: `${years} ${pluralYears(years)}`,
      });
    }
  }

  const total = raw.match(
    /(более|свыше|около)\s+([\d][\d\s]*\d)\s+(?:успешных\s+)?(?:проектов|ремонтов)/iu,
  );
  if (total) {
    const prefix = total[1]?.toLowerCase();
    highlights.push({
      label: "выполненных работ",
      value: `${formatCount(parseCount(total[2] ?? ""))}${prefix === "около" ? "" : "+"}`,
    });
  }

  const business = raw.match(
    /(?:более|свыше|около)\s+([\d][\d\s]*\d)\s+(?:проектов|ремонтов)\s+для\s+юридических/iu,
  );
  if (business) {
    highlights.push({
      label: "для бизнеса",
      value: formatCount(parseCount(business[1] ?? "")),
    });
  }

  if (foundedYear) {
    highlights.push({ label: "год основания", value: foundedYear });
  }

  return highlights;
};
