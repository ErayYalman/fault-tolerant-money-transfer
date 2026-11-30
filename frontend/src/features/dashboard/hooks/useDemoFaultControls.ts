import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query"

import { useAuth } from "@/app/providers/AuthProvider"

import {
  armBankBCreditFailure,
  disarmBankBCreditFailure,
  getDemoFaultStatus,
  type DemoFaultStatusResponse,
} from "@/features/dashboard/api/demo-faults.api"

export const demoFaultQueryKeys = {
  all: ["demo-faults"] as const,

  status: (userId: string) =>
    ["demo-faults", "status", userId] as const,
}

export function useDemoFaultControls() {
  const { user, isAuthenticated, hasRole } = useAuth()
  const queryClient = useQueryClient()

  const queryKey = demoFaultQueryKeys.status(
    user?.id ?? "anonymous",
  )

  const query = useQuery({
    queryKey,

    queryFn: ({ signal }) =>
      getDemoFaultStatus({ signal }),

    enabled:
      isAuthenticated &&
      Boolean(user?.id) &&
      hasRole("ADMIN"),

    staleTime: 0,

    refetchInterval: 5_000,

    refetchIntervalInBackground: false,

    refetchOnWindowFocus: true,

    retry: false,
  })

  const armMutation = useMutation({
    mutationKey: ["demo-faults", "arm-bank-b-credit"],

    mutationFn: () => armBankBCreditFailure(),

    // Tek seferlik kontrol istekleri otomatik tekrarlanmamalı.
    retry: false,

    onSuccess: (status) => {
      queryClient.setQueryData<DemoFaultStatusResponse>(
        queryKey,
        status,
      )
    },
  })

  const disarmMutation = useMutation({
    mutationKey: ["demo-faults", "disarm-bank-b-credit"],

    mutationFn: () => disarmBankBCreditFailure(),

    retry: false,

    onSuccess: (status) => {
      queryClient.setQueryData<DemoFaultStatusResponse>(
        queryKey,
        status,
      )
    },
  })

  return {
    query,
    armMutation,
    disarmMutation,
    isMutating:
      armMutation.isPending || disarmMutation.isPending,
  }
}
