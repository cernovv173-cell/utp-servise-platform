import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Link, createFileRoute } from "@tanstack/react-router";
import { CirclePlus, Search } from "lucide-react";
import { type FormEvent, useMemo, useState } from "react";
import { toast } from "sonner";

import { AppShell, PageTitle, SectionCard } from "@/components/app-shell";

import { AdminBackLink } from "@/features/admin/admin-back-link";
import {
  SamuraiWorkspaceBoundaryNote,
  SamuraiWorkspaceEmptyState,
  SamuraiWorkspaceNavigation,
} from "@/features/admin/samurai-workspace-chrome";
import { clientStageLabels } from "@/features/admin/samurai-workspace-model";
import { useSamuraiWorkspaceQuery } from "@/features/admin/samurai-workspace-query";
import { useAuth } from "@/features/auth/auth-context";
import { isFullAdministrator } from "@/features/auth/staff-access";

import { createAdminSamuraiClient } from "@/lib/api";

const inputClass =
  "min-h-11 w-full rounded-xl border border-[#e4d8c7] bg-[#fffefa] px-3 py-2 text-sm text-[#312923] outline-none transition placeholder:text-[#a79a8b] focus:border-[#ad4b3d] focus:ring-2 focus:ring-[#ad4b3d]/10 dark:border-[#4b4037] dark:bg-[#191715] dark:text-[#f4ead8]";

const ClientCreateForm = ({ token }: { token: string }) => {
  const queryClient = useQueryClient();
  const [name, setName] = useState("");
  const [phone, setPhone] = useState("");
  const [website, setWebsite] = useState("");
  const [address, setAddress] = useState("");
  const [open, setOpen] = useState(false);
  const mutation = useMutation({
    mutationFn: (input: { name: string; phone: string; website: string; address: string }) =>
      createAdminSamuraiClient(token, input),
    onSuccess: async () => {
      setName("");
      setPhone("");
      setWebsite("");
      setAddress("");
      await queryClient.invalidateQueries({ queryKey: ["admin-samurai-workspace", token] });
      toast.success("Карточка клиента сохранена.");
    },
    onError: (error) =>
      toast.error(error instanceof Error ? error.message : "Не удалось сохранить клиента."),
  });
  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const normalizedWebsite =
      website.trim() && !/^https?:\/\//iu.test(website.trim())
        ? `https://${website.trim()}`
        : website.trim();
    mutation.mutate({
      name: name.trim(),
      phone: phone.trim(),
      website: normalizedWebsite,
      address: address.trim(),
    });
  };
  return (
    <SectionCard className="border-[#e9dece] bg-[#fffdf8] p-4 sm:p-5 dark:border-[#42372f] dark:bg-[#211e1b]">
      <button
        type="button"
        aria-expanded={open}
        onClick={() => setOpen((current) => !current)}
        className="flex w-full items-center justify-between gap-3 text-left"
      >
        <span className="flex items-center gap-3">
          <span className="grid size-10 place-items-center rounded-xl bg-[#f3e5d4] text-[#a34438] dark:bg-[#392a25]">
            <CirclePlus size={19} aria-hidden="true" />
          </span>
          <span>
            <span className="block font-semibold">Новый клиент</span>
            <span className="mt-0.5 block text-xs text-[#81766b]">
              Только рабочие контакты — без паролей и секретов
            </span>
          </span>
        </span>
        <span className="rounded-lg border border-[#d8c6ae] px-3 py-2 text-xs font-semibold text-[#6b4237] dark:border-[#51433a] dark:text-[#ecc2b8]">
          {open ? "Свернуть" : "Добавить"}
        </span>
      </button>
      {open && (
        <form onSubmit={submit} className="mt-4 grid gap-3">
          <label className="grid gap-1.5 text-sm font-medium">
            <span>Имя или название&nbsp;*</span>
            <input
              required
              maxLength={120}
              autoComplete="name"
              value={name}
              onChange={(event) => setName(event.target.value)}
              className={inputClass}
            />
          </label>
          <label className="grid gap-1.5 text-sm font-medium">
            <span>Телефон&nbsp;*</span>
            <input
              required
              maxLength={32}
              type="tel"
              autoComplete="tel"
              value={phone}
              onChange={(event) => setPhone(event.target.value)}
              className={inputClass}
            />
          </label>
          <label className="grid gap-1.5 text-sm font-medium">
            <span>Сайт или домен</span>
            <input
              maxLength={255}
              inputMode="url"
              value={website}
              onChange={(event) => setWebsite(event.target.value)}
              className={inputClass}
              placeholder="example.ru"
            />
          </label>
          <label className="grid gap-1.5 text-sm font-medium">
            <span>Адрес или примечание</span>
            <input
              maxLength={500}
              value={address}
              onChange={(event) => setAddress(event.target.value)}
              className={inputClass}
              placeholder="Город или удобное время связи"
            />
          </label>
          <button
            type="submit"
            disabled={mutation.isPending}
            className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl bg-[#a83c31] px-4 text-sm font-semibold text-white transition hover:bg-[#8f3028] disabled:opacity-50"
          >
            {mutation.isPending ? "Сохраняем…" : "Сохранить клиента"}
          </button>
        </form>
      )}
    </SectionCard>
  );
};

const ClientsPage = () => {
  const { user } = useAuth();
  const { query, token } = useSamuraiWorkspaceQuery();
  const [search, setSearch] = useState("");
  const [stage, setStage] = useState("ALL");
  const isFullAdmin = isFullAdministrator(user);
  const clients = useMemo(() => query.data?.clients ?? [], [query.data?.clients]);
  const projects = query.data?.projects ?? [];
  const filteredClients = useMemo(
    () =>
      clients
        .filter((client) => {
          const additionalContacts = client.details.contacts
            .map((contact) => `${contact.name} ${contact.phone}`)
            .join(" ");
          const content =
            `${client.name} ${client.phone} ${client.website} ${client.address} ${additionalContacts}`.toLocaleLowerCase(
              "ru",
            );
          return (
            content.includes(search.trim().toLocaleLowerCase("ru")) &&
            (stage === "ALL" || client.details.pipelineStage === stage)
          );
        })
        .sort((left, right) => left.name.localeCompare(right.name, "ru")),
    [clients, search, stage],
  );

  if (!isFullAdmin)
    return (
      <AppShell active="/admin">
        <PageTitle eyebrow="ЛИЧНЫЙ ИНСТРУМЕНТ" title="Клиенты" action={<AdminBackLink />} />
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
        <PageTitle eyebrow="ЛИЧНЫЙ ИНСТРУМЕНТ" title="Клиенты" action={<AdminBackLink />} />
        <SectionCard>
          <p className="text-sm text-[#71665a]">Загружаем клиентов…</p>
        </SectionCard>
      </AppShell>
    );
  if (query.isError || !query.data || !token)
    return (
      <AppShell active="/admin">
        <PageTitle eyebrow="ЛИЧНЫЙ ИНСТРУМЕНТ" title="Клиенты" action={<AdminBackLink />} />
        <SectionCard>
          <p role="alert" className="text-sm text-rose-700">
            Не удалось загрузить клиентов. Проверьте соединение и попробуйте ещё раз.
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

  return (
    <AppShell active="/admin">
      <PageTitle
        eyebrow="ЛИЧНЫЙ ИНСТРУМЕНТ"
        title="Клиенты"
        description="Контакты, этап отношений и проекты клиента в одном месте."
        action={<AdminBackLink />}
      />
      <div className="space-y-5">
        <SamuraiWorkspaceNavigation />
        <SamuraiWorkspaceBoundaryNote />
        <div className="space-y-4">
          <ClientCreateForm token={token} />
          <SectionCard className="border-[#e9dece] bg-[#fffdf8] p-4 sm:p-5 dark:border-[#42372f] dark:bg-[#211e1b]">
            <div className="mb-4 flex flex-wrap items-end justify-between gap-3">
              <div>
                <p className="text-xs font-bold tracking-[0.16em] text-[#a34438] uppercase">
                  Контакты
                </p>
                <h2 className="mt-1 text-lg font-semibold">Клиенты · {clients.length}</h2>
              </div>
              <label className="flex min-h-10 min-w-48 items-center gap-2 rounded-xl border border-[#e4d8c7] bg-[#fffefa] px-3 dark:border-[#4b4037] dark:bg-[#191715]">
                <Search size={16} className="text-[#918476]" aria-hidden="true" />
                <input
                  aria-label="Поиск клиента"
                  value={search}
                  onChange={(event) => setSearch(event.target.value)}
                  className="w-full bg-transparent text-sm outline-none"
                  placeholder="Имя, телефон, домен"
                />
              </label>
            </div>
            <div className="mb-4 flex flex-wrap items-center gap-2">
              <select
                aria-label="Фильтр по этапу клиента"
                value={stage}
                onChange={(event) => setStage(event.target.value)}
                className={`${inputClass} min-h-9 w-auto py-1`}
              >
                <option value="ALL">Все этапы</option>
                {Object.entries(clientStageLabels).map(([value, label]) => (
                  <option key={value} value={value}>
                    {label}
                  </option>
                ))}
              </select>
              <span className="text-xs text-[#81766b]">
                Воронка: новый → контакт → смета → работа
              </span>
            </div>
            {filteredClients.length === 0 ? (
              <SamuraiWorkspaceEmptyState
                title={clients.length ? "Ничего не найдено" : "Клиентов пока нет"}
                description={
                  clients.length
                    ? "Измените поиск или этап."
                    : "Добавьте первую карточку — клиент появится в этом списке."
                }
              />
            ) : (
              <ul className="grid gap-2 md:grid-cols-2">
                {filteredClients.map((client) => {
                  const clientProjects = projects.filter(
                    (project) => project.clientId === client.id,
                  );
                  return (
                    <li key={client.id}>
                      <Link
                        to="/admin/web-uchet/clients/$clientId"
                        params={{ clientId: client.id }}
                        className="block h-full rounded-2xl border border-[#eee5d8] bg-[#fffefa] p-4 transition hover:border-[#c8887b] hover:shadow-sm dark:border-[#3c332d] dark:bg-[#191715]"
                      >
                        <div className="flex items-start justify-between gap-3">
                          <div className="min-w-0">
                            <p className="truncate font-semibold">{client.name}</p>
                            <p className="mt-1 text-sm text-[#776b5f]">{client.phone}</p>
                          </div>
                          <span className="rounded-full bg-[#f3e9d9] px-2.5 py-1 text-xs font-semibold text-[#755528] dark:bg-[#3a3022] dark:text-[#e4c47d]">
                            {clientStageLabels[client.details.pipelineStage]}
                          </span>
                        </div>
                        <p className="mt-3 truncate text-xs text-[#81766b]">
                          {client.website || "Сайт не указан"} · {clientProjects.length} проектов
                          {client.details.contacts.length > 0
                            ? ` · +${client.details.contacts.length} контактов`
                            : ""}
                        </p>
                      </Link>
                    </li>
                  );
                })}
              </ul>
            )}
          </SectionCard>
        </div>
      </div>
    </AppShell>
  );
};

export const Route = createFileRoute("/admin/web-uchet/clients")({ component: ClientsPage });
