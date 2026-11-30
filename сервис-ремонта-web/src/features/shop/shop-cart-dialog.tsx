import * as Dialog from "@radix-ui/react-dialog";
import { X } from "lucide-react";
import type { ReactNode } from "react";

export const ShopCartDialog = ({
  open,
  onOpenChange,
  children,
}: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  children: ReactNode;
}) => (
  <Dialog.Root open={open} onOpenChange={onOpenChange}>
    <Dialog.Portal>
      <Dialog.Overlay className="fixed inset-0 z-50 bg-slate-950/55 backdrop-blur-sm" />
      <Dialog.Content className="fixed top-1/2 left-1/2 z-50 max-h-[92vh] w-[min(96vw,40rem)] -translate-x-1/2 -translate-y-1/2 overflow-y-auto rounded-2xl border border-slate-200 bg-white p-3 shadow-2xl outline-none sm:p-5 dark:border-slate-700 dark:bg-slate-950">
        <div className="mb-3 flex items-center justify-between gap-4">
          <div>
            <Dialog.Title className="sr-only">Корзина и оформление заказа</Dialog.Title>
            <Dialog.Description className="sr-only">
              Проверьте позиции в корзине и отправьте заказ администратору.
            </Dialog.Description>
          </div>
          <Dialog.Close asChild>
            <button
              type="button"
              aria-label="Закрыть корзину"
              className="ml-auto grid size-10 shrink-0 place-items-center rounded-xl border border-slate-200 text-slate-600 hover:bg-slate-50 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-600 dark:border-slate-700 dark:text-slate-200 dark:hover:bg-slate-800"
            >
              <X size={18} aria-hidden="true" />
            </button>
          </Dialog.Close>
        </div>
        {children}
      </Dialog.Content>
    </Dialog.Portal>
  </Dialog.Root>
);
