import { useQuery } from "@tanstack/react-query"

import { useAuth } from "@/app/providers/AuthProvider"
import { getTransferTrace } from "@/features/transfers/api/transfer-trace.api"

export const transferTraceQueryKeys = {
  all: ["transfer-trace"] as const,

  detail: (userId: string, transferId: string) =>
    ["transfer-trace", userId, transferId] as const,
}

function isTerminalStatus(status: string | undefined): boolean {
  return (
    status === "COMPLETED" ||
    status === "DEBIT_FAILED" ||
    status === "COMPENSATED"
  )
}

export function useTransferTrace(transferId: string | undefined) {
  const { user, isAuthenticated, hasAnyRole } = useAuth()

  return useQuery({
    queryKey: transferTraceQueryKeys.detail(
      user?.id ?? "anonymous",
      transferId ?? "missing",
    ),

    queryFn: ({ signal }) => {
      if (!transferId) {
        throw new Error("Transfer ID bulunamadı.")
      }

      return getTransferTrace(transferId, { signal })
    },

    enabled:
      isAuthenticated &&
      Boolean(user?.id) &&
      Boolean(transferId) &&
      hasAnyRole(["OPERATIONS", "ADMIN"]),

    staleTime: 2_000,

    refetchInterval: (query) => {
      const trace = query.state.data

      if (!trace) {
        return false
      }

      return isTerminalStatus(trace.transfer.status)
        ? false
        : 3_000
    },

    refetchIntervalInBackground: false,

    refetchOnWindowFocus: true,

    retry: false,
  })
}
