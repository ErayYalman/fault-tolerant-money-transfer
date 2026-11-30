import { useQuery } from "@tanstack/react-query"

import { useAuth } from "@/app/providers/AuthProvider"

import { getPlatformObservability } from "@/features/dashboard/api/platform-observability.api"

export const platformObservabilityQueryKeys = {
  all: ["platform-observability"] as const,

  snapshot: (userId: string) =>
    ["platform-observability", "snapshot", userId] as const,
}

export function usePlatformObservability() {
  const { user, isAuthenticated, hasRole } = useAuth()

  return useQuery({
    queryKey: platformObservabilityQueryKeys.snapshot(
      user?.id ?? "anonymous",
    ),

    queryFn: ({ signal }) =>
      getPlatformObservability({ signal }),

    enabled:
      isAuthenticated &&
      Boolean(user?.id) &&
      hasRole("ADMIN"),

    staleTime: 5_000,

    refetchInterval: 10_000,

    refetchIntervalInBackground: false,

    refetchOnWindowFocus: true,

    retry: 1,
  })
}
