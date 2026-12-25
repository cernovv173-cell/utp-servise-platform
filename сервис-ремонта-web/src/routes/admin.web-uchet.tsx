import { createFileRoute } from "@tanstack/react-router";

import { AppShell, PageTitle, SectionCard } from "@/components/app-shell";

import { AdminBackLink } from "@/features/admin/admin-back-link";
import { SamuraiSyncManagement } from "@/features/admin/samurai-sync-management";
import { SamuraiWorkspaceManagement } from "@/features/admin/samurai-workspace-management";
import { useAuth } from "@/features/auth/auth-context";
import { isFullAdministrator } from "@/features/auth/staff-access";

const AdminWebUchetPage = () => {
  const { user } = useAuth();
  const isFullAdmin = isFullAdministrator(user);

  return (
    <AppShell active="/admin">
      <PageTitle
        eyebrow="ЛИЧНЫЙ ИНСТРУМЕНТ"
        title="Жизнь самурая"
        description="Краткая информация о клиентах, создание проектов и синхронизация с приложением."
        action={<AdminBackLink />}
      />
      {isFullAdmin ? (
        <div className="space-y-4">
          <SamuraiWorkspaceManagement />
          <SamuraiSyncManagement />
        </div>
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
