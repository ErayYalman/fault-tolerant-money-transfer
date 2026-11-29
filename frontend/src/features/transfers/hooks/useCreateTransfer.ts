import { useMutation, useQueryClient } from "@tanstack/react-query"

import { accountQueryKeys } from "@/features/accounts/hooks/useAccounts"
import { bankBAccountQueryKeys } from "@/features/accounts/hooks/useBankBAccounts"
import {
  createTransfer,
  type CreateTransferRequest,
} from "@/features/transfers/api/transfers.api"
import { transferQueryKeys } from "@/features/transfers/hooks/transfer-query-keys"

export function useCreateTransfer() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationKey: ["transfers", "create"],

    mutationFn: (request: CreateTransferRequest) =>
      createTransfer(request),

    // Global QueryClient ayarları değişse bile finansal POST isteğini otomatik tekrarlama.
    retry: false,

    onSuccess: async () => {
      await Promise.all([
        queryClient.invalidateQueries({
          queryKey: accountQueryKeys.all,
        }),

        queryClient.invalidateQueries({
          queryKey: bankBAccountQueryKeys.all,
        }),

        queryClient.invalidateQueries({
          queryKey: transferQueryKeys.lists(),
        }),

        queryClient.invalidateQueries({
          queryKey: transferQueryKeys.dashboards(),
        }),
      ])
    },
  })
}