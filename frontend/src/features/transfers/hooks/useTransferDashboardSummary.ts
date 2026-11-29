import { useQuery } from "@tanstack/react-query"

import { useAuth } from "@/app/providers/AuthProvider"
import {
  getTransferDashboardSummary,
  type TransferDashboardSummaryQuery,
} from "@/features/transfers/api/transfers.api"
import { transferQueryKeys } from "@/features/transfers/hooks/transfer-query-keys"

export function useTransferDashboardSummary(
  query: TransferDashboardSummaryQuery,
) {
  const { user, isAuthenticated } = useAuth()

  return useQuery({
    queryKey: transferQueryKeys.dashboard(
      user?.id ?? "anonymous",
      query.fromDate,
      query.toDate,
    ),

    queryFn: ({ signal }) =>
      getTransferDashboardSummary(query, { signal }),

    enabled:
      isAuthenticated &&
      Boolean(user?.id) &&
      Boolean(query.fromDate && query.toDate),

    staleTime: 15_000,
  })
}
