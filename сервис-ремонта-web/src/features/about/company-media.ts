export type CompanyMedia =
  | { kind: "image"; label: string; url: string }
  | { kind: "link"; label: string; url: string }
  | { kind: "video"; label: string; url: string };

const IMAGE_EXTENSION = /\.(avif|gif|jpe?g|png|webp)$/iu;
const VIDEO_EXTENSION = /\.(mov|mp4|ogv|webm)$/iu;

const LINK_LABELS: { label: string; pattern: RegExp }[] = [
  { label: "Канал MAX", pattern: /^(?:www\.)?max\.ru$/iu },
  { label: "ВКонтакте", pattern: /^(?:www\.)?vk\.com$/iu },
  { label: "YouTube", pattern: /^(?:www\.)?(?:youtube\.com|youtu\.be)$/iu },
  { label: "RUTUBE", pattern: /^(?:www\.)?rutube\.ru$/iu },
  { label: "Дзен", pattern: /^(?:www\.)?dzen\.ru$/iu },
  { label: "Telegram", pattern: /^(?:www\.)?t\.me$/iu },
];

const linkLabel = (hostname: string) =>
  LINK_LABELS.find(({ pattern }) => pattern.test(hostname))?.label ??
  hostname.replace(/^www\./iu, "");

export const classifyCompanyMedia = (
  raw: string,
  fallbackLabel = "Материал компании",
): CompanyMedia => {
  try {
    const parsed = new URL(raw);
    if (parsed.protocol !== "http:" && parsed.protocol !== "https:") {
      return { kind: "link", label: fallbackLabel, url: raw };
    }

    if (IMAGE_EXTENSION.test(parsed.pathname)) {
      return { kind: "image", label: "Фотография компании", url: raw };
    }
    if (VIDEO_EXTENSION.test(parsed.pathname)) {
      return { kind: "video", label: "Видео о компании", url: raw };
    }

    return {
      kind: "link",
      label: linkLabel(parsed.hostname),
      url: raw,
    };
  } catch {
    return { kind: "link", label: fallbackLabel, url: raw };
  }
};
