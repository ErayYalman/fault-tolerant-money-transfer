import type {
  components as PaymentAComponents,
  operations as PaymentAOperations,
} from "@/types/generated/payment-a-api"

import type {
  components as PaymentBComponents,
  paths as PaymentBPaths,
} from "@/types/generated/payment-b-api"

import type { ApiRequestOptions } from "@/lib/api/http-client"
import { apiGet, apiPost } from "@/lib/api/http-client"
import { buildQueryString } from "@/lib/api/query-params"

type AccountListOperation = PaymentAOperations["findOwnAccounts"]
type AccountLedgerOperation = PaymentAOperations["findOwnAccountLedger"]
type InternalTransferOperation =
  PaymentAOperations["createInternalTransfer"]

type OpenAccountOperation = PaymentAOperations["openAccount"]

type BankBAccountOpeningOperation = NonNullable<
  PaymentBPaths["/api/v1/bank-b/accounts"]["post"]
>

export type AccountListQuery =
  NonNullable<AccountListOperation["parameters"]["query"]>

export type AccountLedgerQuery =
  NonNullable<AccountLedgerOperation["parameters"]["query"]>

export type AccountLedgerPath =
  AccountLedgerOperation["parameters"]["path"]

export type AccountSummary =
  PaymentAComponents["schemas"]["AccountSummaryResponse"]

export type AccountPageResponse =
  AccountListOperation["responses"][200]["content"]["*/*"]

export type AccountRequestOptions = Omit<
  ApiRequestOptions,
  "method" | "body"
>

export type AccountLedgerRequestOptions = Omit<
  ApiRequestOptions,
  "method" | "body"
>

export type LedgerEntry =
  PaymentAComponents["schemas"]["LedgerEntryResponse"]

export type LedgerEntryPageResponse =
  AccountLedgerOperation["responses"][200]["content"]["*/*"]

export type CreateInternalTransferRequest =
  InternalTransferOperation["requestBody"]["content"]["application/json"]

export type InternalTransferResponse =
  InternalTransferOperation["responses"][201]["content"]["*/*"]

export type OpenAccountRequest =
  OpenAccountOperation["requestBody"]["content"]["application/json"]

export type OpenAccountResponse =
  OpenAccountOperation["responses"][201]["content"]["*/*"]

export type BankBOpenAccountRequest =
  BankBAccountOpeningOperation["requestBody"]["content"]["application/json"]

export type BankBOpenAccountResponse =
  BankBAccountOpeningOperation["responses"][201]["content"]["application/json"]

export type BankBAccountSummary =
  PaymentBComponents["schemas"]["AccountSummaryResponse"]

export type BankBAccountPageResponse =
  PaymentBComponents["schemas"]["AccountPageResponse"]

export type BankBLedgerEntry =
  PaymentBComponents["schemas"]["LedgerEntryResponse"]

export type BankBLedgerPageResponse =
  PaymentBComponents["schemas"]["LedgerEntryPageResponse"]

export type BankBCreateInternalTransferRequest =
  PaymentBComponents["schemas"]["CreateInternalTransferRequest"]

export type BankBInternalTransferResponse = {
  transferId: string
  correlationId: string
  fromAccountId: string
  toAccountId: string
  amount: number
  currency: string
  status: string
  replayed: boolean
  createdAt: string
}

export interface BankBAccountListQuery {
  page?: number
  size?: number
}

export interface BankBAccountLedgerQuery {
  page?: number
  size?: number
}

export type BankBAccountRequestOptions = Omit<
  ApiRequestOptions,
  "method" | "body"
>

/**
 * Authenticated customer's Bank A accounts.
 */
export function listAccounts(
  query: AccountListQuery = {},
  options: AccountRequestOptions = {},
): Promise<AccountPageResponse> {
  return apiGet<AccountPageResponse>(
    `/api/v1/accounts${buildQueryString(query)}`,
    options,
  )
}

/**
 * Opens a new Bank A account for the authenticated customer.
 *
 * The caller must retain and reuse the same idempotency key
 * after an ambiguous result.
 */
export function openBankAAccount(
  request: OpenAccountRequest,
): Promise<OpenAccountResponse> {
  return apiPost<OpenAccountRequest, OpenAccountResponse>(
    "/api/v1/accounts",
    request,
  )
}

/**
 * Paginated ledger entries for an owned Bank A account.
 */
export function getAccountLedger(
  accountId: AccountLedgerPath["accountId"],
  query: AccountLedgerQuery = {},
  options: AccountLedgerRequestOptions = {},
): Promise<LedgerEntryPageResponse> {
  return apiGet<LedgerEntryPageResponse>(
    `/api/v1/accounts/${encodeURIComponent(accountId)}/ledger${buildQueryString(query)}`,
    options,
  )
}

/**
 * Transfer money between two customer-owned Bank A accounts.
 *
 * The caller must retain the idempotency key and reuse the same
 * request payload after an ambiguous result.
 */
export function createInternalTransfer(
  request: CreateInternalTransferRequest,
): Promise<InternalTransferResponse> {
  return apiPost<
    CreateInternalTransferRequest,
    InternalTransferResponse
  >(
    "/api/v1/accounts/internal-transfers",
    request,
  )
}

/**
 * Authenticated customer's Bank B accounts.
 */
export function listBankBAccounts(
  query: BankBAccountListQuery = {},
  options: BankBAccountRequestOptions = {},
): Promise<BankBAccountPageResponse> {
  return apiGet<BankBAccountPageResponse>(
    `/api/v1/bank-b/accounts${buildQueryString(query)}`,
    options,
  )
}

/**
 * Opens a new Bank B account for the authenticated customer.
 *
 * The caller must retain and reuse the same idempotency key
 * after an ambiguous result.
 */
export function openBankBAccount(
  request: BankBOpenAccountRequest,
): Promise<BankBOpenAccountResponse> {
  return apiPost<BankBOpenAccountRequest, BankBOpenAccountResponse>(
    "/api/v1/bank-b/accounts",
    request,
  )
}

/**
 * Paginated ledger entries for an owned Bank B account.
 */
export function getBankBAccountLedger(
  accountId: string,
  query: BankBAccountLedgerQuery = {},
  options: BankBAccountRequestOptions = {},
): Promise<BankBLedgerPageResponse> {
  return apiGet<BankBLedgerPageResponse>(
    `/api/v1/bank-b/accounts/${encodeURIComponent(accountId)}/ledger${buildQueryString(query)}`,
    options,
  )
}

/**
 * Transfer money between two customer-owned Bank B accounts.
 *
 * The same request body and idempotency key must be reused
 * after an ambiguous response.
 */
export function createBankBInternalTransfer(
  request: BankBCreateInternalTransferRequest,
): Promise<BankBInternalTransferResponse> {
  return apiPost<
    BankBCreateInternalTransferRequest,
    BankBInternalTransferResponse
  >(
    "/api/v1/bank-b/accounts/internal-transfers",
    request,
  )
}
