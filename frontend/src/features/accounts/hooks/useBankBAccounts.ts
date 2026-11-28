import { useQuery } from "@tanstack/react-query"

import { useAuth } from "@/app/providers/AuthProvider"
import { listBankBAccounts } from "@/features/accounts/api/accounts.api"

export const bankBAccountQueryKeys = {
  all: ["bank-b-accounts"] as const,

  list: (subject: string, page: number, size: number) =>
    ["bank-b-accounts", "list", subject, page, size] as const,
}

export function useBankBAccounts(page: number, size: number) {
  const { user, isAuthenticated } = useAuth()

  return useQuery({
    queryKey: bankBAccountQueryKeys.list(
      user?.id ?? "anonymous",
      page,
      size,
    ),

    queryFn: ({ signal }) =>
      listBankBAccounts(
        { page, size },
        { signal },
      ),

    enabled: isAuthenticated && Boolean(user?.id),
  })
}
