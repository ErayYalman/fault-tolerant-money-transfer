import { apiGet } from "@/lib/api/http-client"
import type { ApiRequestOptions } from "@/lib/api/http-client"

export type TraceBank = "BANK_A" | "BANK_B"

export type TraceTransferStatus =
  | "PENDING"
  | "DEBIT_REQUESTED"
  | "DEBIT_COMPLETED"
  | "DEBIT_FAILED"
  | "CREDIT_REQUESTED"
  | "CREDIT_FAILED"
  | "COMPLETED"
  | "COMPENSATING"
  | "COMPENSATED"

export type TraceSagaStep =
  | "DEBIT"
  | "CREDIT"
  | "COMPENSATION"
  | "FINISHED"

export interface TransferTraceResponse {
  transfer: {
    transferId: string
    correlationId: string
    sourceBank: TraceBank
    destinationBank: TraceBank
    amount: number
    currency: string
    status: TraceTransferStatus
    failureReason: string | null
    createdAt: string
    updatedAt: string
  }
  saga: {
    currentStep: TraceSagaStep
    updatedAt: string
  } | null
  lifecycleEvents: Array<{
    eventCode: string
    title: string
    description: string | null
    occurredAt: string
  }>
  outboxEvents: Array<{
    eventId: string
    eventType: string
    status: "PENDING" | "PUBLISHED" | string
    createdAt: string
    publishedAt: string | null
  }>
}

export type TransferTraceRequestOptions = Omit<
  ApiRequestOptions,
  "method" | "body"
>

/**
 * Retrieves the read-only Saga trace for a transfer.
 * The backend restricts this endpoint to OPERATIONS and ADMIN.
 */
export function getTransferTrace(
  transferId: string,
  options: TransferTraceRequestOptions = {},
): Promise<TransferTraceResponse> {
  return apiGet<TransferTraceResponse>(
    `/api/v1/platform/transfers/${encodeURIComponent(transferId)}/trace`,
    options,
  )
}
