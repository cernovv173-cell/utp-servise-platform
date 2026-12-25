import { formatSamuraiDate, formatSamuraiMoney } from "@/features/admin/samurai-workspace-model";

import type { SamuraiWorkspaceProject } from "@/lib/api";

const escapeHtml = (value: string | number | null | undefined) =>
  String(value ?? "—").replace(
    /[&<>"']/gu,
    (character) =>
      ({
        "&": "&amp;",
        "<": "&lt;",
        ">": "&gt;",
        '"': "&quot;",
        "'": "&#39;",
      })[character]!,
  );

export const printSamuraiProjectEstimate = (project: SamuraiWorkspaceProject) => {
  const printWindow = window.open("", "_blank");
  if (!printWindow) throw new Error("Разрешите открытие окна печати в браузере.");
  printWindow.opener = null;
  printWindow.document.write("<!doctype html><title>Готовим смету…</title><p>Готовим смету…</p>");

  const items = project.details.estimateItems;
  const rows = items.length
    ? items
        .map(
          (item, index) =>
            `<tr><td>${index + 1}</td><td>${escapeHtml(item.title)}</td><td>${escapeHtml(formatSamuraiMoney(item.amountKopecks))}</td></tr>`,
        )
        .join("")
    : `<tr><td>1</td><td>${escapeHtml(project.title)}</td><td>${escapeHtml(formatSamuraiMoney(project.totalKopecks))}</td></tr>`;
  const total = items.reduce((sum, item) => sum + BigInt(item.amountKopecks), 0n);
  const estimateTotal = items.length
    ? formatSamuraiMoney(total)
    : formatSamuraiMoney(project.totalKopecks);
  let printScheduled = false;
  const schedulePrint = () => {
    if (printScheduled) return;
    printScheduled = true;
    window.setTimeout(() => {
      if (!printWindow.closed) printWindow.print();
    }, 200);
  };
  printWindow.addEventListener("load", schedulePrint, { once: true });
  printWindow.document.open();
  printWindow.document.write(
    `<!doctype html><html lang="ru"><head><meta charset="utf-8"><title>Смета · ${escapeHtml(project.title)}</title><style>@page{size:A4;margin:16mm}body{font:14px Arial,sans-serif;color:#25221e;line-height:1.5}h1{font-size:24px}.meta{color:#6b6258;font-size:12px}table{width:100%;border-collapse:collapse;margin-top:24px}th,td{border:1px solid #d8d0c6;padding:9px;text-align:left}tfoot td{font-weight:bold}.notice{margin-top:24px;color:#6b6258;font-size:12px}</style></head><body><h1>Смета проекта</h1><p class="meta">Сформировано ${escapeHtml(new Date().toLocaleDateString("ru-RU"))}</p><p><strong>Проект:</strong> ${escapeHtml(project.title)}<br><strong>Клиент:</strong> ${escapeHtml(project.clientName ?? "—")}<br><strong>Срок:</strong> ${escapeHtml(formatSamuraiDate(project.deadlineAt))}</p><table><thead><tr><th>№</th><th>Работа или услуга</th><th>Стоимость</th></tr></thead><tbody>${rows}</tbody><tfoot><tr><td colspan="2">Итого по позициям</td><td>${escapeHtml(estimateTotal)}</td></tr></tfoot></table><p class="notice">Предварительная смета для обсуждения. Запись не является подтверждением оплаты или налоговым чеком.</p></body></html>`,
  );
  printWindow.document.close();
  if (printWindow.document.readyState === "complete") schedulePrint();
};
