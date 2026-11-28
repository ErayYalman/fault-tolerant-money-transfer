import { useQuery } from "@tanstack/react-query"

import { useAuth } from "@/app/providers/AuthProvider"
import { getBankBAccountLedger } from "@/features/accounts/api/accounts.api"

export const bankBAccountLedgerQueryKeys = {
  all: ["bank-b-account-ledger"] as const,

  detail: (
    subject: string,
    accountId: string,
    page: number,
    size: number,
  ) =>
    [
      "bank-b-account-ledger",
      subject,
      accountId,
      page,
      size,
    ] as const,
}

export function useBankBAccountLedger(
  accountId: string | undefined,
  page: number,
  size: number,
) {
  const { user, isAuthenticated } = useAuth()

  return useQuery({
    queryKey: bankBAccountLedgerQueryKeys.detail(
      user?.id ?? "anonymous",
      accountId ?? "missing",
      page,
      size,
    ),

    queryFn: ({ signal }) => {
      if (!accountId) {
        throw new Error("Bank B hesap kimliği bulunamadı.")
      }

      return getBankBAccountLedger(
        accountId,
        { page, size },
        { signal },
      )
    },

    enabled:
      isAuthenticated &&
      Boolean(user?.id) &&
      Boolean(accountId),
  })
}
