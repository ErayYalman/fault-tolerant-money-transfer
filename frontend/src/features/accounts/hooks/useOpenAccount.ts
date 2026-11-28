import { useMutation, useQueryClient } from "@tanstack/react-query"

import { useAuth } from "@/app/providers/AuthProvider"

import {
  openBankAAccount,
  openBankBAccount,
  type OpenAccountRequest,
} from "@/features/accounts/api/accounts.api"

import { accountQueryKeys } from "@/features/accounts/hooks/useAccounts"
import { bankBAccountQueryKeys } from "@/features/accounts/hooks/useBankBAccounts"

export type AccountBank = "BANK_A" | "BANK_B"

export interface OpenAccountVariables {
  bank: AccountBank
  currency: string
  idempotencyKey: string
}

export function useOpenAccount() {
  const queryClient = useQueryClient()
  const { user } = useAuth()

  const subject = user?.id ?? "anonymous"

  return useMutation({
    mutationKey: [
      "accounts",
      "open",
      subject,
    ],

    mutationFn: ({
      bank,
      currency,
      idempotencyKey,
    }: OpenAccountVariables) => {
      const request: OpenAccountRequest = {
        currency,
        idempotencyKey,
      }

      if (bank === "BANK_A") {
        return openBankAAccount(request)
      }

      return openBankBAccount(request)
    },

    // Hesap açma POST isteğini otomatik tekrarlama.
    // Belirsiz sonuçlarda aynı idempotency key ile kullanıcı
    // kontrollü tekrar yapılmalıdır.
    retry: false,

    onSuccess: async () => {
      await Promise.all([
        queryClient.invalidateQueries({
          queryKey: accountQueryKeys.all,
        }),

        queryClient.invalidateQueries({
          queryKey: bankBAccountQueryKeys.all,
        }),
      ])
    },
  })
}
