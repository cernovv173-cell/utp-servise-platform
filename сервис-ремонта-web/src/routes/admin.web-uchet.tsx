import { createFileRoute } from "@tanstack/react-router";

import { AppShell, PageTitle, SectionCard } from "@/components/app-shell";

import { AdminBackLink } from "@/features/admin/admin-back-link";
import { SamuraiWorkspaceDashboard } from "@/features/admin/samurai-workspace-dashboard";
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
        description="Клиенты, проекты, задачи, договорённости и деньги — в одном рабочем пространстве."
        action={<AdminBackLink />}
      />
      {isFullAdmin ? (
        <SamuraiWorkspaceDashboard />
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
