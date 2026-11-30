import type { ApiRequestOptions } from "@/lib/api/http-client"
import { apiGet } from "@/lib/api/http-client"

export type ObservabilitySourceStatus =
  | "AVAILABLE"
  | "DEGRADED"
  | "UNAVAILABLE"

export interface PlatformMetricSample {
  labels: Record<string, string>
  sampledAt: string
  value: number
}

export interface PlatformMetricQueryResult {
  available: boolean
  samples: PlatformMetricSample[]
}

export interface PlatformObservabilityResponse {
  checkedAt: string
  sourceStatus: ObservabilitySourceStatus
  metrics: Record<string, PlatformMetricQueryResult>
}

export type PlatformObservabilityRequestOptions = Omit<
  ApiRequestOptions,
  "method" | "body"
>

/**
 * Retrieves the read-only platform observability snapshot.
 *
 * The API Gateway restricts this endpoint to ADMIN users.
 */
export function getPlatformObservability(
  options: PlatformObservabilityRequestOptions = {},
): Promise<PlatformObservabilityResponse> {
  return apiGet<PlatformObservabilityResponse>(
    "/api/v1/platform/observability",
    options,
  )
}
