import {
  type RepairReceiptContext,
  type RepairReceiptOrderDetails,
  formatRepairReceiptRubles,
  getRepairReceiptDocumentModel,
} from "@/features/checks/repair-receipt-document-model";

import type { RepairReceipt } from "@/lib/api";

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

export const buildRepairReceiptPrintHtml = (
  order: RepairReceiptOrderDetails,
  receipt: RepairReceipt,
  context: RepairReceiptContext = {},
) => {
  const document = getRepairReceiptDocumentModel(order, receipt, context);
  const itemRows = document.items.length
    ? document.items
        .map(
          (item) => `<article class="item">
            <strong class="item-name">${escapeHtml(item.name)}</strong>
            <div class="item-details">
              <span>Количество: ${escapeHtml(item.quantity)}</span>
              <span>Цена за единицу: ${escapeHtml(formatRepairReceiptRubles(item.unitPriceRub))}</span>
              <strong>Сумма: ${escapeHtml(formatRepairReceiptRubles(item.totalRub))}</strong>
            </div>
          </article>`,
        )
        .join("")
    : '<p class="empty">Позиции в документе отсутствуют.</p>';
  const bonusLine =
    document.bonusDiscountRub > 0
      ? `<div class="total-line"><dt>${escapeHtml(document.bonusLineLabel)}</dt><dd>−${escapeHtml(formatRepairReceiptRubles(document.bonusDiscountRub))}</dd></div>`
      : "";
  const paymentDetails = document.isPaid
    ? `<div class="payment-details">
        <p><strong>Статус:</strong> ${escapeHtml(document.statusLabel)}</p>
        <p><strong>Дата оплаты:</strong> ${escapeHtml(document.paidAtLabel ?? "не сохранена в системе")}</p>
        <p><strong>Способ оплаты:</strong> ${escapeHtml(document.paymentMethodLabel ?? "не указан в системе")}</p>
      </div>`
    : `<p class="notice"><strong>Оплата ещё не зарегистрирована.</strong> Этот предварительный расчёт не подтверждает получение денежных средств.</p>`;
  const administratorName = document.administratorName
    ? `<strong>${escapeHtml(document.administratorName)}</strong>`
    : '<span class="signature-line"></span>';
  const warrantySection = document.warranty
    ? `<section class="warranty-certificate" aria-label="Гарантийный талон">
        <p class="brand">${escapeHtml(document.serviceName)}</p>
        <h1>Гарантийный талон</h1>
        <p class="document-number">№ талона: <strong>${escapeHtml(document.warranty.number)}</strong></p>
        <section class="meta" aria-label="Сведения о гарантийном ремонте">
          <p><span class="meta-label">Сервисный номер</span><strong>${escapeHtml(document.serviceNumber)}</strong></p>
          <p><span class="meta-label">Клиент</span>${escapeHtml(document.warranty.customerName)}</p>
          <p><span class="meta-label">Адрес клиента</span>${escapeHtml(document.customerAddress)}</p>
          <p><span class="meta-label">Сервис</span>${escapeHtml(document.serviceName)} · ${escapeHtml(document.serviceAddress)}</p>
          <p><span class="meta-label">Устройство</span>${escapeHtml(document.warranty.deviceDescription)}</p>
          <p><span class="meta-label">Мастер</span>${escapeHtml(document.technicianName)}</p>
          <p><span class="meta-label">Выполненные работы</span>${escapeHtml(document.warranty.repairSummary)}</p>
          <p><span class="meta-label">Срок гарантии</span>${escapeHtml(document.warranty.durationLabel)}</p>
          <p><span class="meta-label">Талон выдан</span>${escapeHtml(document.warranty.issuedAtLabel)}</p>
          <p><span class="meta-label">Действует до</span><strong>${escapeHtml(document.warranty.expiresAtLabel)}</strong></p>
        </section>
        <h2>Условия гарантии</h2>
        <p class="warranty-terms">${escapeHtml(document.warranty.terms)}</p>
        <div class="signatures">
          <div class="signature">
            <strong>Администратор сервиса</strong>
            <p>${document.administratorName ? administratorName : "Ф.И.О.: __________________________"}</p>
            <p class="signature-line"></p>
            <p class="signature-caption">Подпись</p>
          </div>
          <div class="signature">
            <strong>Клиент: ${escapeHtml(document.warranty.customerName)}</strong>
            <p class="signature-line"></p>
            <p class="signature-caption">Подпись</p>
          </div>
        </div>
      </section>`
    : '<section class="warranty-not-issued"><h2>Гарантийный талон</h2><p>Талон ещё не сформирован. Он появится после выдачи заказа.</p></section>';
  const requisitesSection = document.companyRequisites
    ? `<section class="requisites" aria-label="Реквизиты сервиса">
        <h2>Реквизиты сервиса</h2>
        <p>${escapeHtml(document.companyRequisites).replace(/\r?\n/gu, "<br>")}</p>
      </section>`
    : "";

  return `<!doctype html>
<html lang="ru">
  <head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>${escapeHtml(document.documentTitle)} · ${escapeHtml(document.serviceNumber)}</title>
    <style>
      @page { margin: 6mm; }
      * { box-sizing: border-box; }
      body { margin: 0; color: #111; background: #fff; font: 12px/1.45 Arial, sans-serif; }
      main { width: 100%; max-width: 180mm; margin: 0 auto; }
      .brand { margin: 0 0 3px; color: #444; font-size: 9px; font-weight: 700; letter-spacing: .08em; text-transform: uppercase; }
      h1 { margin: 0; font-size: 18px; line-height: 1.2; }
      .document-number { margin: 5px 0 0; font-size: 11px; }
      header { padding-bottom: 10px; border-bottom: 2px solid #222; }
      .meta { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 5px 12px; margin: 12px 0; }
      .meta p, .payment-details p { margin: 0; overflow-wrap: anywhere; }
      .meta-label { display: block; color: #555; font-size: 9px; }
      .requisites { margin-top: 10px; padding: 8px; border: 1px solid #bbb; break-inside: avoid; }
      .requisites h2 { margin: 0 0 4px; }
      .requisites p { margin: 0; overflow-wrap: anywhere; }
      h2 { margin: 14px 0 4px; font-size: 12px; }
      .item { padding: 7px 0; border-bottom: 1px dashed #aaa; break-inside: avoid; }
      .item-name { display: block; overflow-wrap: anywhere; }
      .item-details { display: flex; flex-wrap: wrap; justify-content: space-between; gap: 3px 10px; margin-top: 3px; font-size: 10px; }
      .empty { margin: 8px 0; color: #555; }
      .totals { margin: 10px 0 0 auto; max-width: 100%; }
      .total-line { display: flex; justify-content: space-between; gap: 10px; margin: 4px 0; }
      .total-line dt, .total-line dd { margin: 0; }
      .total-final { padding-top: 7px; border-top: 1px solid #222; font-size: 15px; font-weight: 700; }
      .payment-details, .notice { margin-top: 12px; padding-top: 8px; border-top: 1px solid #bbb; }
      .payment-details p + p { margin-top: 3px; }
      .notice { padding: 8px; background: #f1f1f1; }
      .signatures { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 18px; margin-top: 20px; break-inside: avoid; }
      .signature { min-width: 0; }
      .signature-line { display: block; min-height: 22px; border-bottom: 1px solid #555; }
      .signature-caption { margin-top: 4px; color: #444; font-size: 9px; }
      .warranty-certificate { margin-top: 24px; padding-top: 14px; border-top: 2px solid #222; break-before: page; page-break-before: always; }
      .warranty-certificate .meta { margin-bottom: 10px; }
      .warranty-certificate h2 { margin-top: 12px; }
      .warranty-terms { white-space: pre-wrap; overflow-wrap: anywhere; }
      .warranty-not-issued { margin-top: 14px; padding: 8px; border-top: 1px solid #bbb; color: #444; font-size: 10px; }
      footer { margin-top: 14px; padding-top: 8px; border-top: 1px solid #bbb; color: #444; font-size: 9px; }
      @media print { main { max-width: none; } }
    </style>
  </head>
  <body>
    <main>
      <header>
        <p class="brand">${escapeHtml(document.serviceName)} · внутренний документ</p>
        <h1>${escapeHtml(document.documentTitle)}</h1>
        <p class="document-number">№ документа: <strong>${escapeHtml(document.documentNumber)}</strong></p>
      </header>
      <section class="meta" aria-label="Сведения о заказе">
        <p><span class="meta-label">Сервисный номер</span><strong>${escapeHtml(document.serviceNumber)}</strong></p>
        <p><span class="meta-label">Документ сформирован</span>${escapeHtml(document.issuedAtLabel)}</p>
        <p><span class="meta-label">Клиент</span>${escapeHtml(document.customerName)}${document.customerPhone ? `<br>${escapeHtml(document.customerPhone)}` : ""}</p>
        <p><span class="meta-label">Адрес клиента / место ремонта</span>${escapeHtml(document.customerAddress)}</p>
        <p><span class="meta-label">Адрес сервиса</span>${escapeHtml(document.serviceAddress)}</p>
        <p><span class="meta-label">Мастер</span>${escapeHtml(document.technicianName)}</p>
        <p><span class="meta-label">Устройство</span>${escapeHtml(document.deviceDescription)}</p>
      </section>
      ${requisitesSection}
      <section aria-label="Позиции расчёта">
        <h2>Работы и материалы</h2>
        ${itemRows}
      </section>
      <dl class="totals">
        <div class="total-line"><dt>Стоимость по позициям</dt><dd>${escapeHtml(formatRepairReceiptRubles(document.totalRub))}</dd></div>
        ${bonusLine}
        <div class="total-line total-final"><dt>${escapeHtml(document.amountLabel)}</dt><dd>${escapeHtml(formatRepairReceiptRubles(document.amountRub))}</dd></div>
      </dl>
      ${paymentDetails}
      <section class="signatures" aria-label="Подписи">
        <div class="signature">
          <strong>Администратор сервиса</strong>
          <p>${document.administratorName ? administratorName : "Ф.И.О.: __________________________"}</p>
          <p class="signature-line"></p>
          <p class="signature-caption">Подпись</p>
        </div>
        <div class="signature">
          <strong>Клиент</strong>
          <p>${escapeHtml(document.customerName)}</p>
          <p class="signature-line"></p>
          <p class="signature-caption">Подпись</p>
        </div>
      </section>
      ${warrantySection}
      <footer>Внутренний документ сервиса. Не является фискальным кассовым чеком; если по расчёту требуется кассовый чек, он выдаётся отдельно.</footer>
    </main>
  </body>
</html>`;
};

export const printRepairReceipt = (
  order: RepairReceiptOrderDetails,
  receipt: RepairReceipt,
  context: RepairReceiptContext = {},
) => {
  const printWindow = window.open("", "_blank");
  if (!printWindow) {
    throw new Error("Разрешите открытие окна печати в браузере.");
  }

  printWindow.opener = null;
  let printScheduled = false;
  const schedulePrint = () => {
    if (printScheduled || printWindow.closed) return;
    printScheduled = true;
    window.setTimeout(() => {
      if (!printWindow.closed) printWindow.print();
    }, 150);
  };

  printWindow.addEventListener("load", schedulePrint, { once: true });
  printWindow.document.open();
  printWindow.document.write(buildRepairReceiptPrintHtml(order, receipt, context));
  printWindow.document.close();
  if (printWindow.document.readyState === "complete") schedulePrint();
};
