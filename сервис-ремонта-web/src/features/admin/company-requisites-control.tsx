import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import type { FormEvent } from "react";

import { SectionCard } from "@/components/app-shell";

import { useAuth } from "@/features/auth/auth-context";

import { getCompany, updateCompanyRequisites } from "@/lib/api";

export const CompanyRequisitesControl = () => {
  const { token } = useAuth();
  const client = useQueryClient();
  const query = useQuery({ queryKey: ["company"], queryFn: ({ signal }) => getCompany(signal) });
  const mutation = useMutation({
    mutationFn: (requisites: string) => updateCompanyRequisites(token!, requisites),
    onSuccess: async () => {
      await client.invalidateQueries({ queryKey: ["company"] });
    },
  });

  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    mutation.mutate(String(form.get("requisites") ?? ""));
  };

  const company = query.data?.company;

  return (
    <SectionCard>
      <h2 className="font-semibold">Реквизиты сервиса</h2>
      <p className="mt-1 text-sm leading-6 text-slate-500">
        Заполненные данные будут отдельно сохранены и добавлены в печатный расчётный документ. Они
        также отображаются в публичном разделе «О компании» — вносите только сведения, которые можно
        публиковать. Онлайн-касса пока не подключена: приложение не формирует фискальный чек или
        QR-код.
      </p>
      {query.isLoading && <p className="mt-4 text-sm text-slate-500">Загружаем…</p>}
      {query.isError && (
        <p role="alert" className="mt-4 text-sm text-rose-600">
          Не удалось загрузить реквизиты сервиса.
        </p>
      )}
      {company && (
        <form onSubmit={submit} className="mt-4 grid gap-3">
          <label className="grid gap-1.5 text-sm font-medium">
            Текст реквизитов
            <textarea
              key={company.requisites}
              name="requisites"
              rows={5}
              maxLength={2000}
              defaultValue={company.requisites}
              placeholder="Наименование организации или ИП\nИНН\nОГРН/ОГРНИП\nКПП (если есть)\nЮридический адрес"
              className="rounded-lg border border-slate-200 bg-white p-3 font-normal dark:border-slate-700 dark:bg-slate-950"
            />
            <span className="text-xs font-normal text-slate-500">
              До 2000 символов. Укажите только те данные, которые хотите показывать клиентам и
              печатать в документах.
            </span>
          </label>
          {mutation.isError && (
            <p role="alert" className="text-sm text-rose-600">
              Не удалось сохранить реквизиты. Попробуйте ещё раз.
            </p>
          )}
          {mutation.isSuccess && (
            <p className="text-sm text-emerald-600">Реквизиты сервиса сохранены.</p>
          )}
          <button
            type="submit"
            disabled={mutation.isPending}
            className="min-h-10 justify-self-start rounded-xl bg-blue-600 px-4 text-sm font-semibold text-white disabled:opacity-60"
          >
            {mutation.isPending ? "Сохраняем…" : "Сохранить реквизиты"}
          </button>
        </form>
      )}
    </SectionCard>
  );
};
