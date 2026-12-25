import { useQuery } from "@tanstack/react-query";

import { useAuth } from "@/features/auth/auth-context";
import { isFullAdministrator } from "@/features/auth/staff-access";

import { getAdminSamuraiWorkspace } from "@/lib/api";

export const getSamuraiWorkspaceQueryKey = (token: string | null | undefined) =>
  ["admin-samurai-workspace", token] as const;

export const useSamuraiWorkspaceQuery = () => {
  const { token, user } = useAuth();
  const query = useQuery({
    queryKey: getSamuraiWorkspaceQueryKey(token),
    queryFn: ({ signal }) => getAdminSamuraiWorkspace(token!, signal),
    enabled: Boolean(token) && isFullAdministrator(user),
  });
  return { token, query, queryKey: getSamuraiWorkspaceQueryKey(token) };
};
