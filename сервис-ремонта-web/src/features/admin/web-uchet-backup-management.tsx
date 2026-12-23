import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useRef, useState } from "react";
import { toast } from "sonner";

import { SectionCard } from "@/components/app-shell";

import { useAuth } from "@/features/auth/auth-context";

import {
  type WebUchetBackupItem,
  cleanupAdminWebUchetBackups,
  deleteAdminWebUchetBackup,
  downloadAdminWebUchetBackup,
  getAdminWebUchetBackups,
  uploadAdminWebUchetBackup,
} from "@/lib/api";

const MAX_BACKUP_BYTES = 110 * 1024 * 1024;

const formatBytes = (bytes: number) =>
  bytes >= 1024 * 1024
    ? `${(bytes / (1024 * 1024)).toFixed(1)} МБ`
    : `${Math.ceil(bytes / 1024)} КБ`;

const formatDate = (value: string) => new Date(value).toLocaleString("ru-RU");

const saveBlob = (blob: Blob) => {
  const objectUrl = URL.createObjectURL(blob);
  const anchor = document.createElement("a");
  anchor.href = objectUrl;
  anchor.download = "ZhiznSamuraya-backup.wubak";
  anchor.click();
  window.setTimeout(() => URL.revokeObjectURL(objectUrl), 1_000);
};

export const WebUchetBackupManagement = () => {
  const { token } = useAuth();
  const queryClient = useQueryClient();
  const inputRef = useRef<HTMLInputElement>(null);
  const [file, setFile] = useState<File | null>(null);
  const [error, setError] = useState("");
  const [confirmDeleteId, setConfirmDeleteId] = useState<string | null>(null);

  const queryKey = ["admin-web-uchet-backups", token];
  const query = useQuery({
    queryKey,
    queryFn: ({ signal }) => getAdminWebUchetBackups(token!, signal),
    enabled: Boolean(token),
  });
  const refresh = async () => {
    await queryClient.invalidateQueries({ queryKey });
  };

  const upload = useMutation({
    mutationFn: (selected: File) => uploadAdminWebUchetBackup(token!, selected),
    onSuccess: async (result) => {
      setFile(null);
      setError("");
      if (inputRef.current) inputRef.current.value = "";
      toast.success(
        result.cleanupPending
          ? "Копия сохранена; старые файлы пока не удалось полностью очистить."
          : "Зашифрованная копия сохранена на сайте.",
      );
      await refresh();
    },
    onError: (failure) => {
      const message =
        failure instanceof Error
          ? failure.message
          : "Не удалось загрузить резервную копию «Жизни самурая».";
      setError(message);
      toast.error(message);
    },
  });

  const download = useMutation({
    mutationFn: (backupId: string) => downloadAdminWebUchetBackup(token!, backupId),
    onSuccess: saveBlob,
    onError: (failure) =>
      toast.error(failure instanceof Error ? failure.message : "Не удалось скачать копию."),
  });

  const remove = useMutation({
    mutationFn: (backupId: string) => deleteAdminWebUchetBackup(token!, backupId),
    onSuccess: async (result) => {
      setConfirmDeleteId(null);
      toast.success(
        result.cleanupPending
          ? "Копия удалена из списка, но файл ещё не удалось очистить из хранилища."
          : "Резервная копия удалена.",
      );
      await refresh();
    },
    onError: () => toast.error("Не удалось удалить резервную копию."),
  });

  const cleanup = useMutation({
    mutationFn: () => cleanupAdminWebUchetBackups(token!),
    onSuccess: async (result) => {
      toast.success(
        result.cleanupPending ? "Некоторые старые файлы пока не удалены." : "Хранилище очищено.",
      );
      await refresh();
    },
    onError: () => toast.error("Не удалось очистить старые файлы."),
  });

  const chooseFile = (selected: File | null) => {
    setError("");
    if (!selected) {
      setFile(null);
      return;
    }
    if (!selected.name.toLowerCase().endsWith(".wubak")) {
      setFile(null);
      setError("Выберите зашифрованный файл с расширением .wubak.");
      return;
    }
    if (selected.size <= 0 || selected.size > MAX_BACKUP_BYTES) {
      setFile(null);
      setError("Размер файла должен быть не более 110 МБ.");
      return;
    }
    setFile(selected);
  };

  const submit = () => {
    if (!file) {
      setError("Сначала выберите файл .wubak.");
      return;
    }
    upload.mutate(file);
  };

  const data = query.data?.backups;
  const backups = data?.backups ?? [];

  return (
    <SectionCard>
      <div className="space-y-5">
        <div>
          <h2 className="font-semibold">Зашифрованная резервная копия</h2>
          <p className="mt-2 max-w-3xl text-sm leading-6 text-slate-600 dark:text-slate-300">
            Приложение остаётся офлайн: оно не отправляет записи автоматически. На телефоне создайте
            файл <code>.wubak</code> с длинной парольной фразой, затем вручную загрузите его сюда.
            Сайт хранит только зашифрованный файл и технические сведения о размере и дате — пароль
            сюда не вводится и на сервер не передаётся.
          </p>
          <p className="mt-2 max-w-3xl text-sm leading-6 font-medium text-amber-700 dark:text-amber-300">
            Не теряйте парольную фразу: без неё восстановить копию невозможно. Храните пароль
            отдельно от скачанного файла.
          </p>
        </div>

        <div className="grid gap-3 sm:grid-cols-[minmax(0,1fr)_auto] sm:items-end">
          <label className="grid gap-2 text-sm font-medium">
            Зашифрованная копия с телефона (до 110 МБ)
            <input
              ref={inputRef}
              type="file"
              accept=".wubak,application/octet-stream"
              onChange={(event) => chooseFile(event.currentTarget.files?.[0] ?? null)}
              className="min-h-11 w-full rounded-xl border border-slate-200 bg-white text-sm file:mr-3 file:min-h-11 file:border-0 file:bg-slate-100 file:px-4 file:font-semibold dark:border-slate-700 dark:bg-slate-950 dark:file:bg-slate-800"
            />
            <span className="text-xs font-normal text-slate-500">
              {file
                ? `Выбран файл: ${file.name} · ${formatBytes(file.size)}.`
                : "Загрузите только файл .wubak, созданный приложением «Жизнь самурая»."}
            </span>
          </label>
          <button
            type="button"
            onClick={submit}
            disabled={!file || upload.isPending || query.isLoading}
            className="min-h-11 rounded-xl bg-blue-600 px-5 text-sm font-semibold text-white hover:bg-blue-700 disabled:cursor-not-allowed disabled:opacity-50"
          >
            {upload.isPending ? "Загружаем…" : "Сохранить копию"}
          </button>
        </div>

        {error && (
          <p role="alert" className="text-sm text-rose-600">
            {error}
          </p>
        )}

        {data?.pendingDeletionCount ? (
          <div className="flex flex-wrap items-center gap-3 rounded-xl bg-amber-50 p-4 dark:bg-amber-950/30">
            <p className="text-sm text-amber-800 dark:text-amber-200">
              Не удалось удалить старых файлов: {data.pendingDeletionCount}.
            </p>
            <button
              type="button"
              onClick={() => cleanup.mutate()}
              disabled={cleanup.isPending}
              className="min-h-10 rounded-xl border border-amber-300 px-4 text-sm font-semibold text-amber-800 disabled:opacity-50 dark:text-amber-200"
            >
              {cleanup.isPending ? "Очищаем…" : "Повторить очистку"}
            </button>
          </div>
        ) : null}

        <div className="space-y-3 border-t border-slate-100 pt-4 dark:border-slate-800">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h3 className="font-medium">Храним последние {data?.retentionLimit ?? 5} копий</h3>
            <span className="text-sm text-slate-500">Сейчас: {backups.length}</span>
          </div>
          {query.isLoading ? (
            <p className="text-sm text-slate-500">Загружаем список копий…</p>
          ) : query.isError ? (
            <p role="alert" className="text-sm text-rose-600">
              Не удалось получить список резервных копий.
            </p>
          ) : backups.length === 0 ? (
            <p className="text-sm text-slate-500">Здесь пока нет загруженных копий.</p>
          ) : (
            <ul className="space-y-3">
              {backups.map((backup) => (
                <BackupRow
                  key={backup.id}
                  backup={backup}
                  confirming={confirmDeleteId === backup.id}
                  deleting={remove.isPending && confirmDeleteId === backup.id}
                  downloading={download.isPending && download.variables === backup.id}
                  onDownload={() => download.mutate(backup.id)}
                  onDelete={() => setConfirmDeleteId(backup.id)}
                  onConfirmDelete={() => remove.mutate(backup.id)}
                  onCancelDelete={() => setConfirmDeleteId(null)}
                />
              ))}
            </ul>
          )}
        </div>
      </div>
    </SectionCard>
  );
};

type BackupRowProps = {
  backup: WebUchetBackupItem;
  confirming: boolean;
  deleting: boolean;
  downloading: boolean;
  onDownload: () => void;
  onDelete: () => void;
  onConfirmDelete: () => void;
  onCancelDelete: () => void;
};

const BackupRow = ({
  backup,
  confirming,
  deleting,
  downloading,
  onDownload,
  onDelete,
  onConfirmDelete,
  onCancelDelete,
}: BackupRowProps) => (
  <li className="rounded-xl border border-slate-200 p-4 dark:border-slate-700">
    <div className="flex flex-wrap items-start justify-between gap-4">
      <div className="min-w-0 space-y-1">
        <p className="font-medium">{formatDate(backup.createdAt)}</p>
        <p className="text-sm text-slate-500">
          {formatBytes(backup.sizeBytes)} · зашифрованный файл
        </p>
        <p className="font-mono text-xs break-all text-slate-400">SHA-256: {backup.sha256}</p>
      </div>
      <div className="flex flex-wrap gap-2">
        <button
          type="button"
          onClick={onDownload}
          disabled={downloading}
          className="min-h-10 rounded-xl border border-slate-200 px-4 text-sm font-semibold hover:bg-slate-50 disabled:opacity-50 dark:border-slate-700 dark:hover:bg-slate-800"
        >
          {downloading ? "Скачиваем…" : "Скачать"}
        </button>
        <button
          type="button"
          onClick={onDelete}
          className="min-h-10 rounded-xl border border-rose-200 px-4 text-sm font-semibold text-rose-700 hover:bg-rose-50 dark:border-rose-900 dark:text-rose-300"
        >
          Удалить
        </button>
      </div>
    </div>
    {confirming ? (
      <div className="mt-3 flex flex-wrap items-center gap-2 border-t border-slate-100 pt-3 dark:border-slate-800">
        <p className="mr-auto text-sm text-rose-600">Удалить эту копию из хранилища?</p>
        <button
          type="button"
          onClick={onConfirmDelete}
          disabled={deleting}
          className="min-h-9 rounded-lg bg-rose-600 px-3 text-sm font-semibold text-white disabled:opacity-50"
        >
          Подтвердить
        </button>
        <button
          type="button"
          onClick={onCancelDelete}
          className="min-h-9 rounded-lg border border-slate-200 px-3 text-sm dark:border-slate-700"
        >
          Отмена
        </button>
      </div>
    ) : null}
  </li>
);
