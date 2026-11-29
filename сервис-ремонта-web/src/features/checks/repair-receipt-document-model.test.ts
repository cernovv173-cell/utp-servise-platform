import { describe, expect, it } from "vitest";

import { getRepairReceiptDocumentModel } from "@/features/checks/repair-receipt-document-model";
import { buildRepairReceiptPrintHtml } from "@/features/checks/repair-receipt-print";

import type { RepairOrder, RepairReceipt } from "@/lib/api";

const order = {
  serviceNumber: "SRV-2026-001",
  deviceType: "LAPTOP",
  deviceBrand: "Lenovo",
  deviceModel: "ThinkPad",
  address: "г. Пушкино, ул. Лесная, д. 12, кв. 8",
  repairLocation: "CUSTOMER_ADDRESS",
  assignedTechnician: {
    id: "technician-1",
    displayName: "Сергей Мастер",
    phoneNumber: null,
    avatarObjectId: null,
  },
} satisfies Pick<
  RepairOrder,
  | "serviceNumber"
  | "deviceType"
  | "deviceBrand"
  | "deviceModel"
  | "address"
  | "repairLocation"
  | "assignedTechnician"
>;

const warranty = {
  id: "warranty-1",
  orderId: "order-1",
  warrantyNumber: "W-2026-001",
  customerName: "Анна Клиентова",
  deviceType: "LAPTOP",
  repairSummary: "Замена батареи",
  warrantyDays: 365,
  terms: "На выполненные работы и установленную батарею.",
  issuedAt: "2026-11-29T08:00:00.000Z",
  expiresAt: "2027-11-29T00:00:00.000Z",
} satisfies NonNullable<RepairOrder["warranty"]>;

const makeReceipt = (overrides: Partial<RepairReceipt> = {}): RepairReceipt => ({
  id: "receipt-1",
  receiptNumber: "DOC-SRV-2026-001",
  serviceNumber: "SRV-2026-001",
  customerName: "Анна Клиентова",
  customerPhone: "+7 900 000-00-00",
  issuedAt: "2026-11-29T08:00:00.000Z",
  totalRub: 5_000,
  bonusDiscountRub: 500,
  paymentStatus: "PENDING",
  paymentMethod: null,
  paidAt: null,
  itemsSnapshot: [
    { name: "Диагностика", quantity: 1, unitPriceRub: 1_000, totalRub: 1_000 },
    { name: "Замена батареи", quantity: 1, unitPriceRub: 4_000, totalRub: 4_000 },
  ],
  ...overrides,
});

describe("repair receipt document", () => {
  it("labels an unpaid document as a preliminary calculation and separates bonus points", () => {
    const receipt = makeReceipt();
    const document = getRepairReceiptDocumentModel(order, receipt);

    expect(document).toMatchObject({
      documentTitle: "Предварительный расчёт",
      amountLabel: "Предварительно к оплате",
      amountRub: 4_500,
      bonusLineLabel: "Предварительно учтено бонусами",
      statusLabel: "Ожидает оплаты",
      paymentMethodLabel: null,
      paidAtLabel: null,
      deviceDescription: "Ноутбук · Lenovo · ThinkPad",
      customerAddress: "г. Пушкино, ул. Лесная, д. 12, кв. 8",
      technicianName: "Сергей Мастер",
      companyRequisites: "",
      warranty: null,
    });

    const html = buildRepairReceiptPrintHtml(order, receipt);
    expect(html).toContain("Предварительный расчёт");
    expect(html).toContain("Оплата ещё не зарегистрирована.");
    expect(html).toContain("Талон ещё не сформирован");
    expect(html).not.toContain('class="warranty-certificate"');
    expect(html).not.toContain('class="requisites"');
    expect(html).not.toContain("Дата оплаты:");
  });

  it("uses only the saved payment time and method for a paid confirmation", () => {
    const receipt = makeReceipt({
      paymentStatus: "PAID",
      paymentMethod: "CARD_TERMINAL",
      paidAt: "2026-11-29T09:30:00.000Z",
    });
    const document = getRepairReceiptDocumentModel(order, receipt);

    expect(document).toMatchObject({
      documentTitle: "Подтверждение оплаты сервису",
      amountLabel: "Фактически оплачено",
      amountRub: 4_500,
      bonusLineLabel: "Списано бонусных баллов",
      statusLabel: "Оплачено",
      paymentMethodLabel: "Карта через терминал",
    });
    expect(document.paidAtLabel).not.toBeNull();

    const html = buildRepairReceiptPrintHtml(order, receipt);
    expect(html).toContain("Подтверждение оплаты сервису");
    expect(html).toContain("Дата оплаты:");
    expect(html).toContain("Карта через терминал");
  });

  it("escapes customer-controlled text in the printable document", () => {
    const receipt = makeReceipt({
      customerName: "<script>alert('x')</script>",
      itemsSnapshot: [
        { name: "<img src=x onerror=alert(1)>", quantity: 1, unitPriceRub: 5_000, totalRub: 5_000 },
      ],
    });
    const html = buildRepairReceiptPrintHtml(order, receipt);

    expect(html).toContain("&lt;script&gt;");
    expect(html).toContain("&lt;img src=x onerror=alert(1)&gt;");
    expect(html).not.toContain("<script>alert");
    expect(html).not.toContain("<img src=x");
  });

  it("includes service, customer, technician, administrator, and signature details in print", () => {
    const receipt = makeReceipt();
    const html = buildRepairReceiptPrintHtml(order, receipt, {
      company: {
        name: "ЕНОТ СЕРВИС",
        address: "г. Пушкино, ул. Сервисная, д. 4",
        requisites: "ООО «ЕНОТ СЕРВИС»\nИНН 5000000000\nОГРН 1205000000000",
      },
      administratorName: "Владимир Администратор",
    });

    expect(html).toContain("Сергей Мастер");
    expect(html).toContain("г. Пушкино, ул. Лесная, д. 12, кв. 8");
    expect(html).toContain("г. Пушкино, ул. Сервисная, д. 4");
    expect(html).toContain("Владимир Администратор");
    expect(html).toContain("Администратор сервиса");
    expect(html).toContain("Подпись");
    expect(html).toContain("Анна Клиентова");
    expect(html).toContain("Реквизиты сервиса");
    expect(html).toContain("ООО «ЕНОТ СЕРВИС»<br>ИНН 5000000000<br>ОГРН 1205000000000");
    expect(html).not.toContain("QR-код");
  });

  it("escapes requisites before including them in the printed document", () => {
    const html = buildRepairReceiptPrintHtml(order, makeReceipt(), {
      company: {
        name: "ЕНОТ СЕРВИС",
        address: "г. Пушкино, ул. Сервисная, д. 4",
        requisites: "<script>alert('x')</script>",
      },
    });

    expect(html).toContain("&lt;script&gt;alert(&#39;x&#39;)&lt;/script&gt;");
    expect(html).not.toContain("<script>alert");
  });

  it("includes the issued warranty as a separate printable certificate", () => {
    const warrantedOrder = { ...order, warranty };
    const receipt = makeReceipt({ paymentStatus: "PAID" });
    const context = {
      company: {
        name: "ЕНОТ СЕРВИС",
        address: "г. Пушкино, ул. Сервисная, д. 4",
        requisites: "",
      },
      administratorName: "Владимир Администратор",
    };
    const document = getRepairReceiptDocumentModel(warrantedOrder, receipt, context);
    const html = buildRepairReceiptPrintHtml(warrantedOrder, receipt, context);

    expect(document.warranty).toMatchObject({
      number: "W-2026-001",
      durationLabel: "1 год",
      issuedAtLabel: "29.11.2026",
      expiresAtLabel: "29.11.2027",
      repairSummary: "Замена батареи",
    });
    expect(html).toContain('class="warranty-certificate"');
    expect(html).toContain("Гарантийный талон");
    expect(html).toContain("W-2026-001");
    expect(html).toContain("Условия гарантии");
    expect(html).toContain("На выполненные работы и установленную батарею.");
    expect(html).toContain("Владимир Администратор");
    expect(html).toContain("break-before: page");
  });
});
