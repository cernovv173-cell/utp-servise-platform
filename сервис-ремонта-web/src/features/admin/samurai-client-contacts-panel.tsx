import { Phone, Plus, Trash2, UserRoundPlus } from "lucide-react";
import { type FormEvent, useState } from "react";

import { SectionCard } from "@/components/app-shell";

import {
  createSamuraiRecordId,
  samuraiInputClassName,
} from "@/features/admin/samurai-workspace-ui";

import type { SamuraiWorkspaceClient, SamuraiWorkspaceClientDetails } from "@/lib/api";

const toTelHref = (phone: string) => {
  const digits = phone.replace(/\D/gu, "");
  return `tel:${phone.trim().startsWith("+") ? "+" : ""}${digits}`;
};

export const SamuraiClientContactsPanel = ({
  client,
  saving,
  onSave,
}: {
  client: SamuraiWorkspaceClient;
  saving: boolean;
  onSave: (details: SamuraiWorkspaceClientDetails) => Promise<void>;
}) => {
  const [isAdding, setIsAdding] = useState(false);
  const [name, setName] = useState("");
  const [phone, setPhone] = useState("");
  const [error, setError] = useState("");

  const submit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const cleanName = name.trim();
    const cleanPhone = phone.trim();
    if (!cleanName || cleanName.length > 120) {
      setError("Укажите ФИО длиной до 120 символов.");
      return;
    }
    if (
      cleanPhone.length < 5 ||
      cleanPhone.length > 40 ||
      cleanPhone.replace(/\D/gu, "").length < 5
    ) {
      setError("Проверьте номер: нужно не менее пяти цифр и не больше 40 символов.");
      return;
    }

    setError("");
    try {
      await onSave({
        ...client.details,
        contacts: [
          ...client.details.contacts,
          { id: createSamuraiRecordId(), name: cleanName, phone: cleanPhone },
        ],
      });
      setName("");
      setPhone("");
      setIsAdding(false);
    } catch {
      setError("Не удалось сохранить контакт. Данные формы оставлены — попробуйте ещё раз.");
    }
  };

  const removeContact = async (contactId: string, contactName: string) => {
    if (!window.confirm(`Удалить дополнительный контакт «${contactName}»?`)) return;
    setError("");
    try {
      await onSave({
        ...client.details,
        contacts: client.details.contacts.filter((contact) => contact.id !== contactId),
      });
    } catch {
      setError("Не удалось удалить контакт. Обновите страницу и повторите действие.");
    }
  };

  return (
    <SectionCard className="border-[#e9dece] bg-[#fffdf8] p-4 sm:p-5 dark:border-[#42372f] dark:bg-[#211e1b]">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-3">
          <span className="grid size-10 place-items-center rounded-xl bg-[#f3e5d4] text-[#a34438] dark:bg-[#392a25]">
            <UserRoundPlus size={18} aria-hidden="true" />
          </span>
          <div>
            <h2 className="font-semibold">Дополнительные контакты</h2>
            <p className="text-xs text-[#81766b]">{client.details.contacts.length} номеров</p>
          </div>
        </div>
        <button
          type="button"
          aria-expanded={isAdding}
          onClick={() => {
            setError("");
            setIsAdding((current) => !current);
          }}
          className="inline-flex min-h-10 items-center gap-2 rounded-xl border border-[#d8c6ae] px-3 text-sm font-semibold text-[#6b4237] transition hover:bg-[#f8efe2] disabled:opacity-50 dark:border-[#51433a] dark:text-[#ecc2b8]"
        >
          <Plus size={16} aria-hidden="true" />
          {isAdding ? "Свернуть" : "Добавить номер"}
        </button>
      </div>

      <p className="mt-3 rounded-xl bg-[#f8f2e8] px-3 py-2.5 text-xs leading-5 text-[#776b5f] dark:bg-[#2b2621] dark:text-[#c0b5a6]">
        Контакты, добавленные здесь, хранятся только в веб-версии и не синхронизируются с Android.
        Кнопка звонка откроет приложение телефона, если браузер его поддерживает.
      </p>

      {isAdding && (
        <form
          onSubmit={submit}
          className="mt-4 grid gap-2 sm:grid-cols-[1fr_1fr_auto] sm:items-end"
        >
          <label className="grid gap-1 text-xs font-semibold">
            <span>ФИО</span>
            <input
              required
              autoComplete="name"
              maxLength={120}
              value={name}
              onChange={(event) => setName(event.target.value)}
              className={samuraiInputClassName}
              placeholder="Например, Анна Петрова"
            />
          </label>
          <label className="grid gap-1 text-xs font-semibold">
            <span>Телефон</span>
            <input
              required
              autoComplete="tel"
              inputMode="tel"
              maxLength={40}
              type="tel"
              value={phone}
              onChange={(event) => setPhone(event.target.value)}
              className={samuraiInputClassName}
              placeholder="+7 900 000-00-00"
            />
          </label>
          <button
            type="submit"
            disabled={saving}
            className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl bg-[#a83c31] px-4 text-sm font-semibold text-white transition hover:bg-[#8f3028] disabled:opacity-50"
          >
            <Plus size={16} aria-hidden="true" />
            {saving ? "Сохраняем…" : "Сохранить"}
          </button>
        </form>
      )}

      {error && (
        <p role="alert" className="mt-3 text-sm text-rose-700 dark:text-rose-300">
          {error}
        </p>
      )}

      {client.details.contacts.length ? (
        <ul className="mt-3 divide-y divide-[#eee5d8] dark:divide-[#3c332d]">
          {client.details.contacts.map((contact) => (
            <li
              key={contact.id}
              className="flex flex-wrap items-center gap-3 py-3 first:pt-0 last:pb-0"
            >
              <div className="min-w-0 flex-1">
                <p className="truncate font-semibold">{contact.name}</p>
                <a
                  href={toTelHref(contact.phone)}
                  className="mt-1 inline-flex min-h-8 items-center gap-1.5 text-sm text-[#8c3f35] hover:underline dark:text-[#e4a69b]"
                >
                  <Phone size={14} aria-hidden="true" />
                  {contact.phone}
                </a>
              </div>
              <a
                href={toTelHref(contact.phone)}
                className="inline-flex min-h-9 items-center gap-2 rounded-lg border border-[#d8c6ae] px-3 text-xs font-semibold text-[#6b4237] transition hover:bg-[#f8efe2] dark:border-[#51433a] dark:text-[#ecc2b8]"
              >
                <Phone size={14} aria-hidden="true" />
                Позвонить
              </a>
              <button
                type="button"
                onClick={() => void removeContact(contact.id, contact.name)}
                disabled={saving}
                aria-label={`Удалить контакт «${contact.name}»`}
                className="grid size-9 place-items-center rounded-lg text-[#8b7c6e] transition hover:bg-[#f5e8e3] hover:text-[#9f372d] disabled:opacity-50"
              >
                <Trash2 size={15} aria-hidden="true" />
              </button>
            </li>
          ))}
        </ul>
      ) : (
        <p className="mt-4 text-sm text-[#81766b]">Пока есть только основной контакт клиента.</p>
      )}
    </SectionCard>
  );
};
