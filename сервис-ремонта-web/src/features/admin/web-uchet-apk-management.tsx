import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { type FormEvent, useRef, useState } from "react";
import { toast } from "sonner";

import { SectionCard } from "@/components/app-shell";

import { useAuth } from "@/features/auth/auth-context";

import {
  cleanupAdminWebUchetApk,
  deleteAdminWebUchetApk,
  downloadAdminWebUchetApk,
  getAdminWebUchetApk,
  uploadAdminWebUchetApk,
} from "@/lib/api";

const MAX_APK_BYTES = 100 * 1024 * 1024;

const formatBytes = (bytes: number) =>
  bytes >= 1024 * 1024
    ? `${(bytes / (1024 * 1024)).toFixed(1)} МБ`
    : `${Math.ceil(bytes / 1024)} КБ`;

const formatDate = (value: string | null) => (value ? new Date(value).toLocaleString("ru-RU") : "");

export const WebUchetApkManagement = () => {
  const { token } = useAuth();
  const queryClient = useQueryClient();
  const inputRef = useRef<HTMLInputElement>(null);
  const [file, setFile] = useState<File | null>(null);
  const [error, setError] = useState("");
  const [confirmDelete, setConfirmDelete] = useState(false);

  const query = useQuery({
    queryKey: ["admin-web-uchet-apk", token],
    queryFn: ({ signal }) => getAdminWebUchetApk(token!, signal),
    enabled: Boolean(token),
  });

  const refresh = async () => {
    await queryClient.invalidateQueries({ queryKey: ["admin-web-uchet-apk", token] });
  };

  const upload = useMutation({
    mutationFn: (selected: File) => uploadAdminWebUchetApk(token!, selected),
    onSuccess: async (result) => {
      setFile(null);
      setError("");
      if (inputRef.current) inputRef.current.value = "";
      toast.success(
        result.cleanupPending
          ? "APK загружен, но старую копию пока не удалось удалить. Повторите очистку."
          : `«Жизнь самурая» загружено: версия ${result.apk.versionName}, сборка ${result.apk.versionCode}.`,
      );
      await refresh();
    },
    onError: (failure) => {
      const message =
        failure instanceof Error
          ? failure.message
          : "Не удалось загрузить APK приложения «Жизнь самурая».";
      setError(message);
      toast.error(message);
    },
  });

  const download = useMutation({
    mutationFn: () => downloadAdminWebUchetApk(token!),
    onSuccess: (blob) => {
      const objectUrl = URL.createObjectURL(blob);
      const anchor = document.createElement("a");
      anchor.href = objectUrl;
      anchor.download = "ZhiznSamuraya.apk";
      anchor.click();
      window.setTimeout(() => URL.revokeObjectURL(objectUrl), 1_000);
    },
    onError: (failure) =>
      toast.error(failure instanceof Error ? failure.message : "Не удалось скачать APK."),
  });

  const remove = useMutation({
    mutationFn: () => deleteAdminWebUchetApk(token!),
    onSuccess: async (result) => {
      setConfirmDelete(false);
      toast.success(
        result.cleanupPending
          ? "Скачивание отключено, но старую копию не удалось удалить. Повторите очистку."
          : "APK удалён из закрытого раздела.",
      );
      await refresh();
    },
    onError: () => toast.error("Не удалось отключить APK приложения «Жизнь самурая»."),
  });

  const cleanup = useMutation({
    mutationFn: () => cleanupAdminWebUchetApk(token!),
    onSuccess: async (result) => {
      toast.success(
        result.cleanupPending ? "Некоторые старые файлы пока не удалены." : "Старые APK удалены.",
      );
      await refresh();
    },
    onError: () => toast.error("Не удалось очистить старые копии APK."),
  });

  const chooseFile = (selected: File | null) => {
    setError("");
    if (!selected) {
      setFile(null);
      return;
    }
    if (!selected.name.toLowerCase().endsWith(".apk")) {
      setFile(null);
      setError("Выберите файл с расширением .apk.");
      return;
    }
    if (selected.size <= 0 || selected.size > MAX_APK_BYTES) {
      setFile(null);
      setError("Размер APK должен быть не более 100 МБ.");
      return;
    }
    setFile(selected);
  };

  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (!file) {
      setError("Сначала выберите APK-файл.");
      return;
    }
    upload.mutate(file);
  };

  const apk = query.data?.apk;
  const available = apk?.state === "available";

  return (
    <div className="space-y-4">
      <SectionCard>
        <h2 className="font-semibold">Отдельное Android-приложение «Жизнь самурая»</h2>
        <p className="mt-2 max-w-3xl text-sm leading-6 text-slate-600 dark:text-slate-300">
          Здесь хранится только установочный APK: данные клиентов и оплат в него не входят. APK и
          зашифрованные резервные копии не дают доступ к синхронизации. Для неё в разделе «Клиенты и
          проекты» создаётся отдельный одноразовый код, а отправка карточек с телефона требует
          отдельного подтверждения в приложении. Управление резервными копиями остаётся отдельно
          ниже.
        </p>
      </SectionCard>

      <SectionCard>
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div>
            <h2 className="font-semibold">Установочный файл</h2>
            <p className="mt-1 max-w-3xl text-sm leading-6 text-slate-500">
              Загружайте подписанный APK, собранный из исходников в каталоге{" "}
              <code>web-uchet-android</code>. Это отдельное приложение, оно не заменяет клиентское
              Android-приложение сервиса.
            </p>
          </div>
          {available && (
            <button
              type="button"
              onClick={() => download.mutate()}
              disabled={download.isPending}
              className="inline-flex min-h-10 items-center rounded-xl border border-slate-200 px-4 text-sm font-semibold hover:bg-slate-50 disabled:opacity-50 dark:border-slate-700 dark:hover:bg-slate-800"
            >
              {download.isPending ? "Готовим скачивание…" : "Скачать APK"}
            </button>
          )}
        </div>

        <div className="mt-5 rounded-xl border border-slate-100 p-4 text-sm dark:border-slate-800">
          {query.isLoading ? (
            <p className="text-slate-500">Проверяем наличие APK…</p>
          ) : query.isError ? (
            <p role="alert" className="text-rose-600">
              Не удалось получить сведения об APK.
            </p>
          ) : available ? (
            <div className="space-y-2">
              <p className="font-semibold">Закрытый APK доступен полному администратору</p>
              <p className="text-slate-500">
                {apk.fileName} · {formatBytes(apk.sizeBytes ?? 0)} · загружен{" "}
                {formatDate(apk.uploadedAt)}
              </p>
              <p className="font-medium text-slate-700 dark:text-slate-300">
                Версия {apk.versionName} · сборка {apk.versionCode}
              </p>
              {apk.sha256 && (
                <p className="font-mono text-xs break-all text-slate-400">SHA-256: {apk.sha256}</p>
              )}
            </div>
          ) : (
            <p className="text-slate-500">
              APK ещё не загружен. После сборки и подписания его можно добавить здесь.
            </p>
          )}
        </div>

        <form
          onSubmit={submit}
          className="mt-5 grid gap-3 sm:grid-cols-[minmax(0,1fr)_auto] sm:items-end"
        >
          <label className="grid gap-2 text-sm font-medium">
            Новый APK (до 100 МБ)
            <input
              ref={inputRef}
              type="file"
              accept=".apk,application/vnd.android.package-archive"
              onChange={(event) => chooseFile(event.currentTarget.files?.[0] ?? null)}
              className="min-h-11 w-full rounded-xl border border-slate-200 bg-white text-sm file:mr-3 file:min-h-11 file:border-0 file:bg-slate-100 file:px-4 file:font-semibold dark:border-slate-700 dark:bg-slate-950 dark:file:bg-slate-800"
            />
            <span className="text-xs font-normal text-slate-500">
              Сервер проверяет, что пакет приложения — <code>ru.utp.webuchet</code> и версия новее
              текущей.
              {file
                ? ` Выбран файл: ${file.name} · ${formatBytes(file.size)}.`
                : " Данные клиентов и оплат в этот APK не входят."}
            </span>
          </label>
          <button
            type="submit"
            disabled={!file || upload.isPending || query.isLoading}
            className="min-h-11 rounded-xl bg-blue-600 px-5 text-sm font-semibold text-white hover:bg-blue-700 disabled:cursor-not-allowed disabled:opacity-50"
          >
            {upload.isPending ? "Загружаем…" : available ? "Заменить APK" : "Загрузить APK"}
          </button>
        </form>

        {error && (
          <p role="alert" className="mt-3 text-sm text-rose-600">
            {error}
          </p>
        )}
        {Boolean(apk?.pendingDeletionCount) && (
          <div className="mt-4 flex flex-wrap items-center gap-3">
            <p className="text-sm text-amber-700">
              Не удалено старых копий: {apk?.pendingDeletionCount}.
            </p>
            <button
              type="button"
              onClick={() => cleanup.mutate()}
              disabled={cleanup.isPending}
              className="min-h-10 rounded-xl border border-amber-300 px-4 text-sm font-semibold text-amber-800 disabled:opacity-50"
            >
              {cleanup.isPending ? "Очищаем…" : "Повторить очистку"}
            </button>
          </div>
        )}
        {available && (
          <div className="mt-4 border-t border-slate-100 pt-4 dark:border-slate-800">
            {confirmDelete ? (
              <div className="flex flex-wrap items-center gap-3">
                <p className="text-sm text-rose-600">
                  Отключить скачивание и удалить APK из хранилища?
                </p>
                <button
                  type="button"
                  onClick={() => remove.mutate()}
                  disabled={remove.isPending}
                  className="min-h-10 rounded-xl bg-rose-600 px-4 text-sm font-semibold text-white disabled:opacity-50"
                >
                  {remove.isPending ? "Удаляем…" : "Подтвердить"}
                </button>
                <button
                  type="button"
                  onClick={() => setConfirmDelete(false)}
                  className="min-h-10 rounded-xl border border-slate-200 px-4 text-sm dark:border-slate-700"
                >
                  Отмена
                </button>
              </div>
            ) : (
              <button
                type="button"
                onClick={() => setConfirmDelete(true)}
                className="min-h-10 rounded-xl border border-rose-200 px-4 text-sm font-medium text-rose-700 hover:bg-rose-50 dark:border-rose-900 dark:text-rose-300 dark:hover:bg-rose-950"
              >
                Удалить APK
              </button>
            )}
          </div>
        )}
      </SectionCard>
    </div>
  );
};
