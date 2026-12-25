import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Check, Copy, Smartphone, X } from "lucide-react";
import { useState } from "react";
import { toast } from "sonner";

import { SectionCard } from "@/components/app-shell";

import { useAuth } from "@/features/auth/auth-context";

import {
  createAdminSamuraiPairingCode,
  getAdminSamuraiSyncDevices,
  revokeAdminSamuraiSyncDevice,
} from "@/lib/api";

const formatDate = (value: string) => new Date(value).toLocaleString("ru-RU");

export const SamuraiSyncManagement = () => {
  const { token } = useAuth();
  const queryClient = useQueryClient();
  const [pairingCode, setPairingCode] = useState<{ code: string; expiresAt: string } | null>(null);
  const devicesKey = ["admin-samurai-sync-devices", token];
  const devicesQuery = useQuery({
    queryKey: devicesKey,
    queryFn: ({ signal }) => getAdminSamuraiSyncDevices(token!, signal),
    enabled: Boolean(token),
  });

  const generateCode = useMutation({
    mutationFn: () => createAdminSamuraiPairingCode(token!),
    onSuccess: (result) => {
      setPairingCode(result);
      toast.success("Одноразовый код подключения создан.");
    },
    onError: (failure) =>
      toast.error(
        failure instanceof Error ? failure.message : "Не удалось создать код подключения.",
      ),
  });

  const revokeDevice = useMutation({
    mutationFn: (deviceId: string) => revokeAdminSamuraiSyncDevice(token!, deviceId),
    onSuccess: async () => {
      toast.success("Доступ устройства отозван.");
      await queryClient.invalidateQueries({ queryKey: devicesKey });
    },
    onError: (failure) =>
      toast.error(failure instanceof Error ? failure.message : "Не удалось отозвать доступ."),
  });

  const copyCode = async () => {
    if (!pairingCode) return;
    try {
      await navigator.clipboard.writeText(pairingCode.code);
      toast.success("Код скопирован.");
    } catch {
      toast.error("Не удалось скопировать код. Выделите его и скопируйте вручную.");
    }
  };

  return (
    <SectionCard className="p-4 sm:p-5">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="flex items-start gap-3">
          <span className="grid size-10 shrink-0 place-items-center rounded-xl bg-blue-50 text-blue-700 dark:bg-blue-950/60 dark:text-blue-200">
            <Smartphone size={19} aria-hidden="true" />
          </span>
          <div>
            <h2 className="font-semibold">Синхронизация с приложением</h2>
            <p className="mt-1 max-w-2xl text-sm leading-5 text-slate-500 dark:text-slate-400">
              Подключайте телефон отдельным одноразовым кодом. Доступ ограничен клиентами и
              основными полями проектов; пароль REG.RU, оплаты и вложения не передаются.
            </p>
          </div>
        </div>
        <button
          type="button"
          onClick={() => generateCode.mutate()}
          disabled={generateCode.isPending}
          className="min-h-10 rounded-xl border border-blue-200 px-4 text-sm font-semibold text-blue-700 hover:bg-blue-50 disabled:opacity-50 dark:border-blue-900 dark:text-blue-200 dark:hover:bg-blue-950/40"
        >
          {generateCode.isPending ? "Создаём код…" : "Подключить телефон"}
        </button>
      </div>

      {pairingCode && (
        <div className="mt-4 rounded-xl border border-blue-200 bg-blue-50/80 p-4 dark:border-blue-900 dark:bg-blue-950/30">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div>
              <p className="text-xs font-semibold tracking-wide text-blue-800 uppercase dark:text-blue-200">
                Код одноразовый · действует до {formatDate(pairingCode.expiresAt)}
              </p>
              <p className="mt-2 font-mono text-xl font-bold tracking-[0.16em] text-slate-900 dark:text-white">
                {pairingCode.code}
              </p>
            </div>
            <button
              type="button"
              onClick={copyCode}
              className="inline-flex min-h-10 items-center gap-2 rounded-lg bg-white px-3 text-sm font-semibold text-slate-700 shadow-sm hover:bg-slate-100 dark:bg-slate-900 dark:text-slate-100 dark:hover:bg-slate-800"
            >
              <Copy size={16} aria-hidden="true" />
              Скопировать
            </button>
          </div>
          <p className="mt-2 text-xs leading-5 text-blue-900/80 dark:text-blue-100/80">
            Введите этот код в отдельной синхронизации на телефоне. Новый код немедленно отменит
            предыдущий; пароль от сайта в приложении не нужен.
          </p>
        </div>
      )}

      <div className="mt-4 border-t border-slate-100 pt-4 dark:border-slate-800">
        <div className="mb-2 flex items-center justify-between gap-3">
          <h3 className="text-sm font-semibold">Подключённые телефоны</h3>
          <button
            type="button"
            onClick={() => void devicesQuery.refetch()}
            className="text-xs font-medium text-blue-700 hover:underline dark:text-blue-300"
          >
            Обновить список
          </button>
        </div>
        {devicesQuery.isLoading ? (
          <p className="text-sm text-slate-500">Загружаем список…</p>
        ) : devicesQuery.isError ? (
          <p role="alert" className="text-sm text-rose-600">
            Не удалось загрузить подключённые устройства.
          </p>
        ) : devicesQuery.data?.devices.length ? (
          <ul className="space-y-2">
            {devicesQuery.data.devices.map((device) => (
              <li
                key={device.id}
                className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-slate-100 px-3 py-2 dark:border-slate-800"
              >
                <div className="min-w-0">
                  <p className="truncate text-sm font-medium">{device.name}</p>
                  <p className="text-xs text-slate-500">
                    {device.revokedAt
                      ? `Доступ отозван ${formatDate(device.revokedAt)}`
                      : device.lastSyncAt
                        ? `Синхронизация ${formatDate(device.lastSyncAt)}`
                        : `Подключено ${formatDate(device.createdAt)} · ещё не синхронизировалось`}
                  </p>
                </div>
                {device.revokedAt ? (
                  <span className="inline-flex items-center gap-1 text-xs text-slate-400">
                    <X size={14} aria-hidden="true" />
                    Отключено
                  </span>
                ) : (
                  <button
                    type="button"
                    onClick={() => {
                      if (window.confirm(`Отозвать доступ устройства «${device.name}»?`)) {
                        revokeDevice.mutate(device.id);
                      }
                    }}
                    disabled={revokeDevice.isPending}
                    className="inline-flex min-h-9 items-center gap-1 rounded-lg px-2 text-xs font-semibold text-rose-700 hover:bg-rose-50 disabled:opacity-50 dark:text-rose-300 dark:hover:bg-rose-950/40"
                  >
                    <Check size={14} aria-hidden="true" />
                    Отозвать доступ
                  </button>
                )}
              </li>
            ))}
          </ul>
        ) : (
          <p className="text-sm text-slate-500">Пока нет подключённых телефонов.</p>
        )}
      </div>
    </SectionCard>
  );
};
