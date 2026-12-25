import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Link, createFileRoute } from "@tanstack/react-router";
import { ArrowLeft, Globe2, MapPin, Phone, Save } from "lucide-react";
import { type FormEvent, useState } from "react";
import { toast } from "sonner";

import { AppShell, PageTitle, SectionCard } from "@/components/app-shell";

import { SamuraiClientContactsPanel } from "@/features/admin/samurai-client-contacts-panel";
import { SamuraiClientHistoryPanel } from "@/features/admin/samurai-client-history-panel";
import {
  SamuraiWorkspaceBoundaryNote,
  SamuraiWorkspaceNavigation,
} from "@/features/admin/samurai-workspace-chrome";
import {
  clientStageLabels,
  formatSamuraiDate,
  formatSamuraiMoney,
  getProjectBalanceKopecks,
  projectStatusLabels,
} from "@/features/admin/samurai-workspace-model";
import { useSamuraiWorkspaceQuery } from "@/features/admin/samurai-workspace-query";
import { samuraiInputClassName } from "@/features/admin/samurai-workspace-ui";
import { useAuth } from "@/features/auth/auth-context";
import { isFullAdministrator } from "@/features/auth/staff-access";

import {
  type SamuraiWorkspaceClient,
  type SamuraiWorkspaceClientDetails,
  type SamuraiWorkspaceProject,
  updateAdminSamuraiClient,
  updateAdminSamuraiClientDetails,
} from "@/lib/api";

export const Route = createFileRoute("/admin/web-uchet/clients/$clientId")({
  component: ClientPage,
});

const phoneHref = (phone: string) => {
  const digits = phone.replace(/\D/gu, "");
  return `tel:${phone.trim().startsWith("+") ? "+" : ""}${digits}`;
};

const safeWebsiteHref = (website: string) => {
  try {
    const url = new URL(/^https?:\/\//iu.test(website) ? website : `https://${website}`);
    return url.protocol === "https:" || url.protocol === "http:" ? url.toString() : null;
  } catch {
    return null;
  }
};

const ClientProfile = ({
  client,
  projects,
  token,
}: {
  client: SamuraiWorkspaceClient;
  projects: SamuraiWorkspaceProject[];
  token: string;
}) => {
  const queryClient = useQueryClient();
  const [name, setName] = useState(client.name);
  const [phone, setPhone] = useState(client.phone);
  const [website, setWebsite] = useState(client.website);
  const [address, setAddress] = useState(client.address);
  const [notesDraft, setNotesDraft] = useState<string | null>(null);
  const notes = notesDraft ?? client.details.notes;
  const [editing, setEditing] = useState(false);
  const queryKey = ["admin-samurai-workspace", token] as const;
  const clientProjects = projects.filter((project) => project.clientId === client.id);
  const websiteHref = client.website ? safeWebsiteHref(client.website) : null;

  const detailsMutation = useMutation({
    mutationFn: (details: SamuraiWorkspaceClientDetails) =>
      updateAdminSamuraiClientDetails(token, client.id, {
        expectedDetailsRevision: client.detailsRevision,
        details,
      }),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey });
      toast.success("Данные клиента сохранены.");
    },
    onError: async (error) => {
      await queryClient.invalidateQueries({ queryKey });
      toast.error(error instanceof Error ? error.message : "Не удалось сохранить данные клиента.");
    },
  });

  const clientMutation = useMutation({
    mutationFn: () =>
      updateAdminSamuraiClient(token, client.id, {
        expectedRevision: client.revision,
        name: name.trim(),
        phone: phone.trim(),
        website: website.trim(),
        address: address.trim(),
      }),
    onSuccess: async () => {
      setEditing(false);
      await queryClient.invalidateQueries({ queryKey });
      toast.success("Карточка клиента обновлена.");
    },
    onError: async (error) => {
      await queryClient.invalidateQueries({ queryKey });
      toast.error(error instanceof Error ? error.message : "Не удалось обновить клиента.");
    },
  });

  const saveDetails = (details: SamuraiWorkspaceClientDetails) =>
    detailsMutation.mutateAsync(details).then(() => undefined);

  const submitClient = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (!name.trim()) return;
    clientMutation.mutate();
  };

  const saveNotes = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    void saveDetails({ ...client.details, notes: notes.trim() })
      .then(() => setNotesDraft(null))
      .catch(() => undefined);
  };

  return (
    <AppShell active="/admin">
      <PageTitle
        eyebrow="КАРТОЧКА КЛИЕНТА"
        title={client.name}
        description={`${clientProjects.length} ${clientProjects.length === 1 ? "проект" : "проектов"} · карточка и дополнительные контакты веб-версии`}
        action={
          <Link
            to="/admin/web-uchet/clients"
            className="inline-flex min-h-10 items-center gap-2 rounded-xl border border-[#d8c6ae] bg-[#fffdf8] px-3 text-sm font-semibold text-[#6b4237] hover:bg-[#f8efe2] dark:border-[#51433a] dark:bg-[#211e1b] dark:text-[#ecc2b8]"
          >
            <ArrowLeft size={16} aria-hidden="true" />К клиентам
          </Link>
        }
      />
      <div className="space-y-4">
        <SamuraiWorkspaceNavigation />
        <SamuraiWorkspaceBoundaryNote />

        <SectionCard className="border-[#e9dece] bg-[#fffdf8] p-4 sm:p-5 dark:border-[#42372f] dark:bg-[#211e1b]">
          <div className="flex flex-wrap items-start justify-between gap-4">
            <div className="min-w-0 flex-1">
              <div className="flex flex-wrap items-center gap-2">
                <h2 className="text-lg font-semibold">Основной контакт</h2>
                <span className="rounded-full bg-[#f3e9d9] px-2.5 py-1 text-xs font-semibold text-[#755528] dark:bg-[#3a3022] dark:text-[#e4c47d]">
                  {clientStageLabels[client.details.pipelineStage]}
                </span>
              </div>
              <p className="mt-2 text-sm text-[#776b5f]">{client.phone}</p>
              <div className="mt-3 flex flex-wrap gap-2">
                <a
                  href={phoneHref(client.phone)}
                  className="inline-flex min-h-10 items-center gap-2 rounded-xl bg-[#a83c31] px-3.5 text-sm font-semibold text-white hover:bg-[#8f3028]"
                >
                  <Phone size={16} aria-hidden="true" />
                  Позвонить
                </a>
                {websiteHref && (
                  <a
                    href={websiteHref}
                    target="_blank"
                    rel="noreferrer"
                    className="inline-flex min-h-10 items-center gap-2 rounded-xl border border-[#d8c6ae] px-3.5 text-sm font-semibold text-[#6b4237] hover:bg-[#f8efe2] dark:border-[#51433a] dark:text-[#ecc2b8]"
                  >
                    <Globe2 size={16} aria-hidden="true" />
                    Сайт
                  </a>
                )}
              </div>
              {client.address && (
                <p className="mt-3 flex items-start gap-2 text-sm text-[#776b5f]">
                  <MapPin size={16} className="mt-0.5 shrink-0" aria-hidden="true" />
                  {client.address}
                </p>
              )}
              {client.website && !websiteHref && (
                <p className="mt-2 text-sm text-[#776b5f]">Сайт: {client.website}</p>
              )}
            </div>
            <div className="flex flex-wrap items-center gap-2">
              <select
                aria-label="Этап клиента"
                value={client.details.pipelineStage}
                disabled={detailsMutation.isPending}
                onChange={(event) =>
                  void saveDetails({
                    ...client.details,
                    pipelineStage: event.target
                      .value as SamuraiWorkspaceClientDetails["pipelineStage"],
                  }).catch(() => undefined)
                }
                className={`${samuraiInputClassName} min-h-10 w-auto py-1.5`}
              >
                {Object.entries(clientStageLabels).map(([value, label]) => (
                  <option key={value} value={value}>
                    {label}
                  </option>
                ))}
              </select>
              <button
                type="button"
                aria-expanded={editing}
                onClick={() => setEditing((current) => !current)}
                className="min-h-10 rounded-xl border border-[#d8c6ae] px-3 text-sm font-semibold text-[#6b4237] hover:bg-[#f8efe2] dark:border-[#51433a] dark:text-[#ecc2b8]"
              >
                {editing ? "Свернуть" : "Изменить карточку"}
              </button>
            </div>
          </div>
          {editing && (
            <form
              onSubmit={submitClient}
              className="mt-4 grid gap-3 border-t border-[#eee5d8] pt-4 sm:grid-cols-2 dark:border-[#3c332d]"
            >
              <label className="grid gap-1 text-xs font-semibold">
                <span>Имя или название</span>
                <input
                  required
                  maxLength={120}
                  value={name}
                  onChange={(event) => setName(event.target.value)}
                  className={samuraiInputClassName}
                />
              </label>
              <label className="grid gap-1 text-xs font-semibold">
                <span>Основной телефон</span>
                <input
                  required
                  type="tel"
                  minLength={5}
                  maxLength={32}
                  value={phone}
                  onChange={(event) => setPhone(event.target.value)}
                  className={samuraiInputClassName}
                />
              </label>
              <label className="grid gap-1 text-xs font-semibold">
                <span>Сайт</span>
                <input
                  maxLength={255}
                  inputMode="url"
                  value={website}
                  onChange={(event) => setWebsite(event.target.value)}
                  className={samuraiInputClassName}
                />
              </label>
              <label className="grid gap-1 text-xs font-semibold">
                <span>Адрес или примечание</span>
                <input
                  maxLength={500}
                  value={address}
                  onChange={(event) => setAddress(event.target.value)}
                  className={samuraiInputClassName}
                />
              </label>
              <button
                type="submit"
                disabled={clientMutation.isPending}
                className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl bg-[#a83c31] px-4 text-sm font-semibold text-white disabled:opacity-50 sm:col-span-2"
              >
                <Save size={16} aria-hidden="true" />
                {clientMutation.isPending ? "Сохраняем…" : "Сохранить карточку"}
              </button>
            </form>
          )}
        </SectionCard>

        <SamuraiClientContactsPanel
          client={client}
          saving={detailsMutation.isPending}
          onSave={saveDetails}
        />

        <div className="grid gap-4 xl:grid-cols-[0.8fr_1.2fr]">
          <SectionCard className="border-[#e9dece] bg-[#fffdf8] p-4 sm:p-5 dark:border-[#42372f] dark:bg-[#211e1b]">
            <h2 className="font-semibold">Заметки о клиенте</h2>
            <p className="mt-1 text-xs text-[#81766b]">Без паролей и платёжных реквизитов</p>
            <form onSubmit={saveNotes} className="mt-3 grid gap-2">
              <textarea
                rows={4}
                maxLength={3000}
                value={notes}
                onChange={(event) => setNotesDraft(event.target.value)}
                disabled={detailsMutation.isPending}
                className={samuraiInputClassName}
                placeholder="Предпочтительный способ связи, важные договорённости…"
              />
              <button
                type="submit"
                disabled={detailsMutation.isPending || notes === client.details.notes}
                className="inline-flex min-h-10 items-center justify-center gap-2 rounded-xl border border-[#d8c6ae] px-3 text-sm font-semibold text-[#6b4237] hover:bg-[#f8efe2] disabled:opacity-50 dark:border-[#51433a] dark:text-[#ecc2b8]"
              >
                <Save size={15} aria-hidden="true" />
                {detailsMutation.isPending ? "Сохраняем…" : "Сохранить заметку"}
              </button>
            </form>
          </SectionCard>

          <SectionCard className="border-[#e9dece] bg-[#fffdf8] p-4 sm:p-5 dark:border-[#42372f] dark:bg-[#211e1b]">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div>
                <h2 className="font-semibold">Проекты клиента · {clientProjects.length}</h2>
                <p className="mt-1 text-xs text-[#81766b]">Сроки и остатки по связанным проектам</p>
              </div>
              <Link
                to="/admin/web-uchet/projects"
                className="text-sm font-semibold text-[#a34438] hover:underline"
              >
                Новый проект
              </Link>
            </div>
            {clientProjects.length ? (
              <ul className="mt-3 divide-y divide-[#eee5d8] dark:divide-[#3c332d]">
                {clientProjects.map((project) => {
                  const balance = getProjectBalanceKopecks(project);
                  return (
                    <li key={project.id} className="flex flex-wrap items-center gap-3 py-3">
                      <Link
                        to="/admin/web-uchet/projects/$projectId"
                        params={{ projectId: project.id }}
                        className="min-w-0 flex-1 font-semibold hover:text-[#a83c31]"
                      >
                        <span className="block truncate">{project.title}</span>
                        <span className="mt-1 block text-xs font-normal text-[#81766b]">
                          {projectStatusLabels[project.status]} · срок{" "}
                          {formatSamuraiDate(project.deadlineAt)}
                        </span>
                      </Link>
                      <span className="text-sm font-semibold">
                        Остаток {formatSamuraiMoney(balance > 0n ? balance : 0n)}
                      </span>
                    </li>
                  );
                })}
              </ul>
            ) : (
              <p className="mt-4 text-sm text-[#81766b]">У этого клиента пока нет проектов.</p>
            )}
          </SectionCard>
        </div>

        <SamuraiClientHistoryPanel
          client={client}
          saving={detailsMutation.isPending}
          onSave={(details) => void saveDetails(details).catch(() => undefined)}
        />
      </div>
    </AppShell>
  );
};

function ClientPage() {
  const { user } = useAuth();
  const { clientId } = Route.useParams();
  const { query, token } = useSamuraiWorkspaceQuery();
  const isFullAdmin = isFullAdministrator(user);
  const clients = query.data?.clients ?? [];
  const client = clients.find((item) => item.id === clientId);

  if (!isFullAdmin)
    return (
      <AppShell active="/admin">
        <PageTitle eyebrow="ЛИЧНЫЙ ИНСТРУМЕНТ" title="Клиент" />
        <SectionCard>
          <p className="text-sm text-slate-500">
            Этот раздел доступен только полному администратору.
          </p>
        </SectionCard>
      </AppShell>
    );
  if (query.isLoading)
    return (
      <AppShell active="/admin">
        <PageTitle eyebrow="ЛИЧНЫЙ ИНСТРУМЕНТ" title="Клиент" />
        <SectionCard>
          <p className="text-sm text-[#71665a]">Загружаем карточку клиента…</p>
        </SectionCard>
      </AppShell>
    );
  if (query.isError || !query.data || !token)
    return (
      <AppShell active="/admin">
        <PageTitle eyebrow="ЛИЧНЫЙ ИНСТРУМЕНТ" title="Клиент" />
        <SectionCard>
          <p role="alert" className="text-sm text-rose-700">
            Не удалось загрузить карточку клиента.
          </p>
          <button
            type="button"
            onClick={() => void query.refetch()}
            className="mt-3 rounded-xl border border-slate-200 px-4 py-2 text-sm font-semibold"
          >
            Повторить
          </button>
        </SectionCard>
      </AppShell>
    );
  if (!client)
    return (
      <AppShell active="/admin">
        <PageTitle eyebrow="ЛИЧНЫЙ ИНСТРУМЕНТ" title="Клиент не найден" />
        <SectionCard>
          <p className="text-sm text-[#71665a]">Карточка удалена или недоступна.</p>
          <Link
            to="/admin/web-uchet/clients"
            className="mt-3 inline-flex min-h-10 items-center gap-2 text-sm font-semibold text-[#a34438] hover:underline"
          >
            <ArrowLeft size={16} aria-hidden="true" />К списку клиентов
          </Link>
        </SectionCard>
      </AppShell>
    );

  return (
    <ClientProfile
      key={`${client.id}:${client.revision}`}
      client={client}
      projects={query.data.projects}
      token={token}
    />
  );
}
