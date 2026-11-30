import type { ApiRequestOptions } from "@/lib/api/http-client"
import { apiGet, apiRequest } from "@/lib/api/http-client"

export interface DemoFaultStatusResponse {
  enabled: boolean
  bankBCreditFailureArmed: boolean
}

export type DemoFaultRequestOptions = Omit<
  ApiRequestOptions,
  "method" | "body"
>

const DEMO_FAULTS_PATH = "/api/v1/platform/demo/faults"

/**
 * Reads the current demo fault-injection state.
 * The backend restricts this endpoint to ADMIN.
 */
export function getDemoFaultStatus(
  options: DemoFaultRequestOptions = {},
): Promise<DemoFaultStatusResponse> {
  return apiGet<DemoFaultStatusResponse>(
    DEMO_FAULTS_PATH,
    options,
  )
}

/**
 * Arms a one-shot Bank B credit failure.
 */
export function armBankBCreditFailure(
  options: DemoFaultRequestOptions = {},
): Promise<DemoFaultStatusResponse> {
  return apiRequest<DemoFaultStatusResponse>(
    `${DEMO_FAULTS_PATH}/bank-b-credit-failure`,
    {
      ...options,
      method: "POST",
    },
  )
}

/**
 * Disarms the one-shot Bank B credit failure.
 */
export function disarmBankBCreditFailure(
  options: DemoFaultRequestOptions = {},
): Promise<DemoFaultStatusResponse> {
  return apiRequest<DemoFaultStatusResponse>(
    `${DEMO_FAULTS_PATH}/bank-b-credit-failure/disarm`,
    {
      ...options,
      method: "POST",
    },
  )
}
