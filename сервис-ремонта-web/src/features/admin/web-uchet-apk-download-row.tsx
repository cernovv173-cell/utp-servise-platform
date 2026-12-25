import { useMutation, useQuery } from "@tanstack/react-query";
import { Link } from "@tanstack/react-router";
import { toast } from "sonner";

import { SectionCard } from "@/components/app-shell";

import { useAuth } from "@/features/auth/auth-context";
import { isFullAdministrator } from "@/features/auth/staff-access";

import { downloadAdminWebUchetApk, getAdminWebUchetApk } from "@/lib/api";

const formatBytes = (bytes: number) =>
  bytes >= 1024 * 1024
    ? `${(bytes / (1024 * 1024)).toFixed(1)} МБ`
    : `${Math.ceil(bytes / 1024)} КБ`;

export const WebUchetApkDownloadRow = () => {
  const { token, user } = useAuth();
  const isFullAdmin = isFullAdministrator(user);

  const query = useQuery({
    queryKey: ["admin-web-uchet-apk", token],
    queryFn: ({ signal }) => getAdminWebUchetApk(token!, signal),
    enabled: isFullAdmin && Boolean(token),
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

  if (!isFullAdmin) return null;

  const apk = query.data?.apk;
  const available = apk?.state === "available";

  return (
    <SectionCard>
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div className="min-w-0">
          <h2 className="font-semibold">Жизнь самурая — личное приложение</h2>
          {query.isLoading ? (
            <p className="mt-1 text-sm text-slate-500">Проверяем наличие APK…</p>
          ) : query.isError ? (
            <p role="alert" className="mt-1 text-sm text-rose-600">
              Не удалось проверить установочный файл.
            </p>
          ) : available ? (
            <p className="mt-1 text-sm text-slate-500">
              Версия {apk.versionName ?? "—"} · сборка {apk.versionCode ?? "—"}
              {apk.sizeBytes ? ` · ${formatBytes(apk.sizeBytes)}` : ""}
            </p>
          ) : (
            <p className="mt-1 text-sm text-slate-500">
              APK ещё не загружен. Его можно добавить в управлении приложением.
            </p>
          )}
        </div>
        <div className="flex flex-wrap items-center gap-2">
          {available && (
            <button
              type="button"
              onClick={() => download.mutate()}
              disabled={download.isPending}
              className="inline-flex min-h-10 items-center rounded-xl border border-slate-200 px-4 text-sm font-semibold hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-50 dark:border-slate-700 dark:hover:bg-slate-800"
            >
              {download.isPending ? "Готовим скачивание…" : "Скачать APK"}
            </button>
          )}
          <Link
            to="/admin/web-uchet-files"
            className="inline-flex min-h-10 items-center rounded-xl bg-blue-600 px-4 text-sm font-semibold text-white hover:bg-blue-700"
          >
            Управление APK и копиями
          </Link>
        </div>
      </div>
      {apk?.sha256 && available && (
        <p className="mt-3 font-mono text-xs break-all text-slate-400">SHA-256: {apk.sha256}</p>
      )}
    </SectionCard>
  );
};
