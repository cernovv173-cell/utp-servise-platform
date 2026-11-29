import { ChevronDown } from "lucide-react";

import {
  type RepairReceiptContext,
  formatRepairReceiptRubles,
  getRepairReceiptDocumentModel,
} from "@/features/checks/repair-receipt-document-model";

import type { RepairOrder, RepairReceipt } from "@/lib/api";

export const RepairReceiptDocument = ({
  order,
  receipt,
  context,
}: {
  order: RepairOrder;
  receipt: RepairReceipt;
  context?: RepairReceiptContext;
}) => {
  const document = getRepairReceiptDocumentModel(order, receipt, context);

  return (
    <details className="group mt-4 overflow-hidden rounded-xl border border-slate-200 bg-white text-slate-900 dark:border-slate-700 dark:bg-slate-950 dark:text-slate-100">
      <summary className="flex cursor-pointer list-none items-center justify-between gap-3 bg-slate-50 p-4 hover:bg-slate-100 focus-visible:outline-2 focus-visible:outline-offset-[-2px] focus-visible:outline-blue-500 dark:bg-slate-900 dark:hover:bg-slate-800 [&::-webkit-details-marker]:hidden">
        <span className="min-w-0">
          <span className="block truncate text-sm font-semibold">{document.documentTitle}</span>
          <span className="mt-1 block text-xs text-slate-500 dark:text-slate-400">
            № {document.documentNumber} · {document.statusLabel}
          </span>
        </span>
        <span className="flex shrink-0 items-center gap-2">
          <span className="text-right">
            <span className="block text-[11px] text-slate-500 dark:text-slate-400">
              {document.amountLabel}
            </span>
            <span className="block text-sm font-semibold tabular-nums">
              {formatRepairReceiptRubles(document.amountRub)}
            </span>
          </span>
          <ChevronDown
            size={18}
            aria-hidden="true"
            className="shrink-0 text-slate-500 transition-transform group-open:rotate-180 dark:text-slate-400"
          />
        </span>
      </summary>
      <article
        aria-label={`${document.documentTitle}, заявка ${document.serviceNumber}`}
        className="border-t border-slate-200 p-4 dark:border-slate-700"
      >
        <header className="flex flex-wrap items-start justify-between gap-3 border-b border-slate-200 pb-3 dark:border-slate-700">
          <div>
            <p className="text-xs font-semibold tracking-wide text-slate-500 uppercase dark:text-slate-400">
              {document.serviceName} · внутренний документ
            </p>
            <h3 className="mt-1 text-base font-semibold">{document.documentTitle}</h3>
          </div>
          <div className="text-sm sm:text-right">
            <p>
              № документа <span className="font-semibold">{document.documentNumber}</span>
            </p>
            <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
              Сформирован {document.issuedAtLabel}
            </p>
          </div>
        </header>

        <dl className="mt-3 grid gap-x-5 gap-y-2 text-sm sm:grid-cols-2">
          <div>
            <dt className="text-xs text-slate-500 dark:text-slate-400">Сервисный номер</dt>
            <dd className="mt-0.5 font-medium">{document.serviceNumber}</dd>
          </div>
          <div>
            <dt className="text-xs text-slate-500 dark:text-slate-400">Клиент</dt>
            <dd className="mt-0.5 font-medium">{document.customerName}</dd>
            {document.customerPhone && (
              <dd className="text-slate-600 dark:text-slate-300">{document.customerPhone}</dd>
            )}
          </div>
          <div>
            <dt className="text-xs text-slate-500 dark:text-slate-400">
              Адрес клиента / место ремонта
            </dt>
            <dd className="mt-0.5 font-medium">{document.customerAddress}</dd>
          </div>
          <div>
            <dt className="text-xs text-slate-500 dark:text-slate-400">Адрес сервиса</dt>
            <dd className="mt-0.5 font-medium">{document.serviceAddress}</dd>
          </div>
          <div>
            <dt className="text-xs text-slate-500 dark:text-slate-400">Мастер</dt>
            <dd className="mt-0.5 font-medium">{document.technicianName}</dd>
          </div>
          <div className="sm:col-span-2">
            <dt className="text-xs text-slate-500 dark:text-slate-400">Устройство</dt>
            <dd className="mt-0.5 font-medium">{document.deviceDescription}</dd>
          </div>
        </dl>

        <div className="mt-4 overflow-x-auto">
          <table className="w-full min-w-[30rem] border-collapse text-left text-sm">
            <caption className="sr-only">Работы и материалы в расчётном документе</caption>
            <thead>
              <tr className="border-b border-slate-200 text-xs text-slate-500 dark:border-slate-700 dark:text-slate-400">
                <th className="py-2 pr-3 font-medium" scope="col">
                  Работа или материал
                </th>
                <th className="px-2 py-2 text-right font-medium" scope="col">
                  Кол-во
                </th>
                <th className="px-2 py-2 text-right font-medium" scope="col">
                  Цена
                </th>
                <th className="py-2 pl-2 text-right font-medium" scope="col">
                  Сумма
                </th>
              </tr>
            </thead>
            <tbody>
              {document.items.map((item, index) => (
                <tr
                  key={`${item.name}-${index}`}
                  className="border-b border-slate-100 last:border-0 dark:border-slate-800"
                >
                  <th className="py-2 pr-3 font-medium" scope="row">
                    {item.name}
                  </th>
                  <td className="px-2 py-2 text-right tabular-nums">{item.quantity}</td>
                  <td className="px-2 py-2 text-right whitespace-nowrap tabular-nums">
                    {formatRepairReceiptRubles(item.unitPriceRub)}
                  </td>
                  <td className="py-2 pl-2 text-right font-medium whitespace-nowrap tabular-nums">
                    {formatRepairReceiptRubles(item.totalRub)}
                  </td>
                </tr>
              ))}
              {document.items.length === 0 && (
                <tr>
                  <td className="py-3 text-slate-500" colSpan={4}>
                    Позиции в документе отсутствуют.
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>

        <dl className="mt-4 ml-auto grid max-w-sm gap-2 text-sm">
          <div className="flex justify-between gap-4">
            <dt>Стоимость по позициям</dt>
            <dd className="font-medium tabular-nums">
              {formatRepairReceiptRubles(document.totalRub)}
            </dd>
          </div>
          {document.bonusDiscountRub > 0 && (
            <div className="flex justify-between gap-4">
              <dt>{document.bonusLineLabel}</dt>
              <dd className="font-medium tabular-nums">
                −{formatRepairReceiptRubles(document.bonusDiscountRub)}
              </dd>
            </div>
          )}
          <div className="flex justify-between gap-4 border-t border-slate-200 pt-2 font-semibold dark:border-slate-700">
            <dt>{document.amountLabel}</dt>
            <dd className="text-base tabular-nums">
              {formatRepairReceiptRubles(document.amountRub)}
            </dd>
          </div>
        </dl>

        {document.companyRequisites && (
          <section
            aria-label="Реквизиты сервиса"
            className="mt-4 rounded-xl border border-slate-200 p-4 dark:border-slate-700"
          >
            <h4 className="text-sm font-semibold">Реквизиты сервиса</h4>
            <p className="mt-2 text-sm leading-6 whitespace-pre-wrap text-slate-600 dark:text-slate-300">
              {document.companyRequisites}
            </p>
          </section>
        )}

        <div className="mt-3 border-t border-slate-100 pt-3 text-sm dark:border-slate-800">
          <p className="font-medium">Статус: {document.statusLabel}</p>
          {document.isPaid ? (
            <>
              <p className="mt-1">
                Дата оплаты: {document.paidAtLabel ?? "не сохранена в системе"}
              </p>
              <p>Способ оплаты: {document.paymentMethodLabel ?? "не указан в системе"}</p>
            </>
          ) : (
            <p className="mt-1 text-slate-600 dark:text-slate-300">
              Оплата ещё не зарегистрирована. Этот предварительный расчёт не подтверждает получение
              денежных средств.
            </p>
          )}
        </div>

        <section
          aria-label="Подписи администратора и клиента"
          className="mt-4 grid gap-4 border-t border-slate-100 pt-4 text-sm sm:grid-cols-2 dark:border-slate-800"
        >
          <div>
            <p className="font-medium">Администратор сервиса</p>
            <p className="mt-2 min-h-6">
              {document.administratorName || "Ф.И.О.: ______________________________"}
            </p>
            <p className="mt-2 h-6 border-b border-slate-400" aria-hidden="true" />
            <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">Подпись</p>
          </div>
          <div>
            <p className="font-medium">Клиент: {document.customerName}</p>
            <p className="mt-2 h-6" aria-hidden="true" />
            <p className="mt-2 h-6 border-b border-slate-400" aria-hidden="true" />
            <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">Подпись</p>
          </div>
        </section>

        {document.warranty ? (
          <section
            aria-label="Гарантийный талон"
            className="mt-4 rounded-xl border border-emerald-200 bg-emerald-50/70 p-4 dark:border-emerald-900 dark:bg-emerald-950/30"
          >
            <div className="flex flex-wrap items-start justify-between gap-2">
              <div>
                <p className="text-xs font-semibold tracking-wide text-emerald-800 uppercase dark:text-emerald-300">
                  Гарантийный талон
                </p>
                <h4 className="mt-1 font-semibold">№ {document.warranty.number}</h4>
              </div>
              <p className="text-sm font-medium">
                {document.warranty.durationLabel} · до {document.warranty.expiresAtLabel}
              </p>
            </div>
            <dl className="mt-3 grid gap-x-5 gap-y-2 text-sm sm:grid-cols-2">
              <div>
                <dt className="text-xs text-slate-500 dark:text-slate-400">Клиент</dt>
                <dd className="mt-0.5 font-medium">{document.warranty.customerName}</dd>
              </div>
              <div>
                <dt className="text-xs text-slate-500 dark:text-slate-400">Устройство</dt>
                <dd className="mt-0.5 font-medium">{document.warranty.deviceDescription}</dd>
              </div>
              <div className="sm:col-span-2">
                <dt className="text-xs text-slate-500 dark:text-slate-400">Работы</dt>
                <dd className="mt-0.5 font-medium">{document.warranty.repairSummary}</dd>
              </div>
              <div>
                <dt className="text-xs text-slate-500 dark:text-slate-400">Выдан</dt>
                <dd className="mt-0.5 font-medium">{document.warranty.issuedAtLabel}</dd>
              </div>
              <div className="sm:col-span-2">
                <dt className="text-xs text-slate-500 dark:text-slate-400">Условия гарантии</dt>
                <dd className="mt-0.5 font-medium whitespace-pre-wrap">
                  {document.warranty.terms}
                </dd>
              </div>
            </dl>
          </section>
        ) : (
          <p className="mt-4 rounded-xl border border-slate-200 p-4 text-sm text-slate-500 dark:border-slate-700 dark:text-slate-400">
            Гарантийный талон ещё не сформирован. Он появится после выдачи заказа.
          </p>
        )}

        <p className="mt-4 border-t border-slate-100 pt-3 text-xs leading-5 text-slate-500 dark:border-slate-800 dark:text-slate-400">
          Внутренний документ сервиса. Не является фискальным кассовым чеком; если по расчёту
          требуется кассовый чек, он выдаётся отдельно. Подписи на распечатке ставятся вручную.
        </p>
      </article>
    </details>
  );
};
