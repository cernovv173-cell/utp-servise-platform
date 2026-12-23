import { createFileRoute } from "@tanstack/react-router";

import { AppShell, PageTitle, SectionCard } from "@/components/app-shell";

import { AdminBackLink } from "@/features/admin/admin-back-link";
import { WebUchetApkManagement } from "@/features/admin/web-uchet-apk-management";
import { useAuth } from "@/features/auth/auth-context";
import { isFullAdministrator } from "@/features/auth/staff-access";

const AdminWebUchetPage = () => {
  const { user } = useAuth();
  const isFullAdmin = isFullAdministrator(user);

  return (
    <AppShell active="/admin">
      <PageTitle
        eyebrow="ЛИЧНЫЙ ИНСТРУМЕНТ"
        title="ВебУчёт — Android APK"
        description="Закрытая загрузка установочного файла личного офлайн-приложения."
        action={<AdminBackLink />}
      />
      {isFullAdmin ? (
        <WebUchetApkManagement />
      ) : (
        <SectionCard>
          <p className="text-sm text-slate-500">
            Этот раздел доступен только полному администратору.
          </p>
        </SectionCard>
      )}
    </AppShell>
  );
};

export const Route = createFileRoute("/admin/web-uchet")({ component: AdminWebUchetPage });
