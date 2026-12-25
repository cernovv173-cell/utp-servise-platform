import { createFileRoute } from "@tanstack/react-router";

import { AppShell, PageTitle, SectionCard } from "@/components/app-shell";

import { AdminBackLink } from "@/features/admin/admin-back-link";
import {
  SamuraiWorkspaceBoundaryNote,
  SamuraiWorkspaceNavigation,
} from "@/features/admin/samurai-workspace-chrome";
import { WebUchetApkManagement } from "@/features/admin/web-uchet-apk-management";
import { WebUchetBackupManagement } from "@/features/admin/web-uchet-backup-management";
import { useAuth } from "@/features/auth/auth-context";
import { isFullAdministrator } from "@/features/auth/staff-access";

const AdminWebUchetFilesPage = () => {
  const { user } = useAuth();
  const isFullAdmin = isFullAdministrator(user);

  return (
    <AppShell active="/admin">
      <PageTitle
        eyebrow="ЛИЧНЫЙ ИНСТРУМЕНТ"
        title="APK и копии «Жизнь самурая»"
        description="Загрузка установочного файла и управление резервными копиями приложения."
        action={<AdminBackLink />}
      />
      {isFullAdmin ? (
        <div className="space-y-4">
          <SamuraiWorkspaceNavigation />
          <SamuraiWorkspaceBoundaryNote />
          <WebUchetApkManagement />
          <WebUchetBackupManagement />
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

export const Route = createFileRoute("/admin/web-uchet-files")({
  component: AdminWebUchetFilesPage,
});
