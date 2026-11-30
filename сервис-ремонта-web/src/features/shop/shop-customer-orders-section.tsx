import { SectionCard } from "@/components/app-shell";

import type { ShopOrder } from "@/lib/api";

import { CustomerOrderCard } from "./shop-storefront-items";

export const ShopCustomerOrdersSection = ({
  orders,
  isLoading,
  isError,
  isResponding,
  onRefresh,
  onDeliveryResponse,
  onCancelPickup,
}: {
  orders: ShopOrder[];
  isLoading: boolean;
  isError: boolean;
  isResponding: boolean;
  onRefresh: () => void;
  onDeliveryResponse: (orderId: string, accept: boolean) => void;
  onCancelPickup: (orderId: string) => void;
}) => (
  <section className="mt-8" aria-labelledby="my-shop-orders-heading">
    <div className="mb-3 flex items-center justify-between gap-3">
      <h2 id="my-shop-orders-heading" className="text-lg font-semibold">
        Мои заказы магазина
      </h2>
      <button
        type="button"
        onClick={onRefresh}
        className="min-h-9 rounded-lg px-3 text-sm font-medium text-blue-700 hover:bg-blue-50 dark:text-cyan-300 dark:hover:bg-blue-950/40"
      >
        Обновить
      </button>
    </div>
    {isLoading && (
      <SectionCard>
        <p className="text-sm text-slate-500">Загружаем заказы…</p>
      </SectionCard>
    )}
    {isError && (
      <SectionCard>
        <p role="alert" className="text-sm text-rose-600">
          Не удалось загрузить заказы магазина.
        </p>
      </SectionCard>
    )}
    {!isLoading && !isError && orders.length === 0 && (
      <SectionCard>
        <p className="text-sm text-slate-500">Пока нет заказов магазина.</p>
      </SectionCard>
    )}
    {orders.length > 0 && (
      <div className="grid gap-3 md:grid-cols-2">
        {orders.map((order) => (
          <CustomerOrderCard
            key={order.id}
            order={order}
            onDeliveryResponse={onDeliveryResponse}
            onCancelPickup={onCancelPickup}
            isResponding={isResponding}
          />
        ))}
      </div>
    )}
  </section>
);
