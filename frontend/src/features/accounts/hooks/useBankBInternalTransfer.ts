import { useMutation, useQueryClient } from "@tanstack/react-query"

import { useAuth } from "@/app/providers/AuthProvider"

import {
  createBankBInternalTransfer,
  type BankBCreateInternalTransferRequest,
} from "@/features/accounts/api/accounts.api"

import { bankBAccountQueryKeys } from "@/features/accounts/hooks/useBankBAccounts"

import {
  bankBAccountLedgerQueryKeys,
} from "@/features/accounts/hooks/useBankBAccountLedger"

export function useCreateBankBInternalTransfer() {
  const queryClient = useQueryClient()
  const { user } = useAuth()

  const subject = user?.id ?? "anonymous"

  return useMutation({
    mutationKey: [
      "bank-b-accounts",
      "internal-transfer",
      subject,
    ],

    mutationFn: (request: BankBCreateInternalTransferRequest) =>
      createBankBInternalTransfer(request),

    retry: false,

    onSuccess: (_result, request) => {
      void queryClient.invalidateQueries({
        queryKey: bankBAccountQueryKeys.all,
      })

      if (request.fromAccountId) {
        void queryClient.invalidateQueries({
          queryKey: [
            ...bankBAccountLedgerQueryKeys.all,
            subject,
            request.fromAccountId,
          ],
        })
      }

      if (request.toAccountId) {
        void queryClient.invalidateQueries({
          queryKey: [
            ...bankBAccountLedgerQueryKeys.all,
            subject,
            request.toAccountId,
          ],
        })
      }
    },
  })
}
