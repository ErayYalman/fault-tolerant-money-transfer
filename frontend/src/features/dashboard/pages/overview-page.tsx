import { useState } from "react"

import {
  Activity,
  AlertCircle,
  ArrowLeftRight,
  ArrowUpRight,
  CalendarClock,
  CheckCircle2,
  Clock3,
  RefreshCw,
  ShieldAlert,
  ShieldCheck,
  WalletCards,
  type LucideIcon,
} from "lucide-react"
import { Link } from "react-router"

import { AccessDeniedPage } from "@/app/AccessDeniedPage"
import { useAuth } from "@/app/providers/AuthProvider"
import { AdminOverviewPage } from "@/features/dashboard/pages/admin-overview-page"

import {
  type AccountSummary,
  type BankBAccountSummary,
} from "@/features/accounts/api/accounts.api"
import { useAccounts } from "@/features/accounts/hooks/useAccounts"
import { useBankBAccounts } from "@/features/accounts/hooks/useBankBAccounts"

import {
  type TransferResponse,
  type TransferStatus,
} from "@/features/transfers/api/transfers.api"
import { useTransfers } from "@/features/transfers/hooks/useTransfers"

import { DailyMetricsCharts } from "@/features/reconciliation/components/daily-metrics-charts"
import { useReconciliationDailySummary } from "@/features/reconciliation/hooks/useReconciliation"

import { TransferActivitySection } from "@/features/dashboard/components/transfer-activity-section"

import {
  ApiAuthenticationError,
  ApiError,
  ApiNetworkError,
  ApiTimeoutError,
} from "@/lib/api/api-error"

import { Button } from "@/components/ui/button"
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card"

const ACCOUNT_PAGE_SIZE = 100
const TRANSFER_PAGE_SIZE = 20
const RECENT_TRANSFER_COUNT = 5

const OPERATIONS_RANGE_PRESETS = [
  { days: 7, label: "7 gün" },
  { days: 30, label: "30 gün" },
  { days: 90, label: "90 gün" },
  { days: 365, label: "1 yıl" },
] as const

function getIstanbulBusinessDate(): string {
  const parts = new Intl.DateTimeFormat("en-GB", {
    timeZone: "Europe/Istanbul",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).formatToParts(new Date())

  const values = new Map(
    parts.map((part) => [part.type, part.value]),
  )

  const year = values.get("year") ?? "2026"
  const month = values.get("month") ?? "01"
  const day = values.get("day") ?? "01"

  return `${year}-${month}-${day}`
}

function shiftBusinessDate(value: string, days: number): string {
  const date = new Date(`${value}T00:00:00.000Z`)
  date.setUTCDate(date.getUTCDate() + days)

  return date.toISOString().slice(0, 10)
}

function formatBusinessDate(value: string): string {
  const [year, month, day] = value.split("-")

  return `${day}.${month}.${year}`
}

const STATUS_PRESENTATIONS: Record<
  TransferStatus,
  { label: string; className: string }
> = {
  PENDING: {
    label: "Beklemede",
    className: "bg-muted text-muted-foreground",
  },
  DEBIT_REQUESTED: {
    label: "Borçlandırma bekleniyor",
    className: "bg-amber-100 text-amber-800",
  },
  DEBIT_COMPLETED: {
    label: "Borçlandırma tamamlandı",
    className: "bg-amber-100 text-amber-800",
  },
  DEBIT_FAILED: {
    label: "Borçlandırma başarısız",
    className: "bg-destructive/10 text-destructive",
  },
  CREDIT_REQUESTED: {
    label: "Alacaklandırma bekleniyor",
    className: "bg-amber-100 text-amber-800",
  },
  CREDIT_FAILED: {
    label: "Alacaklandırma başarısız",
    className: "bg-destructive/10 text-destructive",
  },
  COMPLETED: {
    label: "Tamamlandı",
    className: "bg-primary/10 text-primary",
  },
  COMPENSATING: {
    label: "Telafi devam ediyor",
    className: "bg-amber-100 text-amber-800",
  },
  COMPENSATED: {
    label: "Telafi edildi",
    className: "bg-muted text-muted-foreground",
  },
}

function formatCount(value: number): string {
  return new Intl.NumberFormat("tr-TR").format(value)
}

function formatMoney(
  amount: number | undefined,
  currency: string | undefined,
): string {
  if (typeof amount !== "number" || !Number.isFinite(amount)) {
    return "—"
  }

  const normalizedCurrency = currency?.toUpperCase()

  if (normalizedCurrency) {
    try {
      return new Intl.NumberFormat("tr-TR", {
        style: "currency",
        currency: normalizedCurrency,
      }).format(amount)
    } catch {
      // Geçersiz para biriminde sayısal gösterime geri dön.
    }
  }

  return new Intl.NumberFormat("tr-TR", {
    minimumFractionDigits: 2,
    maximumFractionDigits: 4,
  }).format(amount)
}

function formatDate(value: string | undefined): string {
  if (!value) {
    return "Tarih bilgisi bulunamadı"
  }

  const date = new Date(value)

  if (Number.isNaN(date.getTime())) {
    return "Geçersiz tarih"
  }

  return new Intl.DateTimeFormat("tr-TR", {
    dateStyle: "medium",
    timeStyle: "short",
    timeZone: "Europe/Istanbul",
  }).format(date)
}

function getShortId(value: string | undefined): string {
  return value ? `${value.slice(0, 8)}…` : "—"
}

function isTerminalStatus(
  status: TransferResponse["status"],
): boolean {
  return (
    status === "COMPLETED" ||
    status === "DEBIT_FAILED" ||
    status === "COMPENSATED"
  )
}

function getStatusPresentation(
  status: TransferResponse["status"],
) {
  if (!status) {
    return {
      label: "Durum bilinmiyor",
      className: "bg-muted text-muted-foreground",
    }
  }

  return STATUS_PRESENTATIONS[status]
}

function getApiErrorMessage(error: unknown): string {
  if (error instanceof ApiAuthenticationError) {
    return "Oturum doğrulanamadı. Yeniden giriş yaparak tekrar deneyin."
  }

  if (error instanceof ApiNetworkError) {
    return "API Gateway servisine ulaşılamadı. Servislerin çalıştığını kontrol edin."
  }

  if (error instanceof ApiTimeoutError) {
    return "İstek zamanında yanıt vermedi. Daha sonra tekrar deneyin."
  }

  if (error instanceof ApiError) {
    if (error.status === 401) {
      return "Oturumunuz doğrulanamadı. Tekrar giriş yapmanız gerekiyor."
    }

    if (error.status === 403) {
      return "Bu verileri görüntüleme yetkiniz bulunmuyor."
    }

    if (error.status >= 500) {
      return "İlgili servis şu anda yanıt veremiyor."
    }
  }

  return "Veriler alınırken beklenmeyen bir hata oluştu."
}

function getGreetingName(
  name: string | undefined,
  username: string | undefined,
): string {
  const candidate = name?.trim() || username?.trim()

  if (!candidate) {
    return "Hoş geldiniz"
  }

  return `Merhaba, ${candidate}`
}

function AccountBalanceCard({
  bankAAccounts,
  bankBAccounts,
  bankATotalElements,
  bankBTotalElements,
  bankAError,
  bankBError,
}: {
  bankAAccounts: AccountSummary[]
  bankBAccounts: BankBAccountSummary[]
  bankATotalElements: number
  bankBTotalElements: number
  bankAError?: unknown
  bankBError?: unknown
}) {
  const groupedBalances = new Map<
    string,
    {
      bank: "BANK_A" | "BANK_B"
      currency: string
      balance: number
      accountCount: number
    }
  >()

  const allAccounts = [
    ...bankAAccounts.map((account) => ({
      bank: "BANK_A" as const,
      account,
    })),
    ...bankBAccounts.map((account) => ({
      bank: "BANK_B" as const,
      account,
    })),
  ]

  for (const { bank, account } of allAccounts) {
    if (
      typeof account.balance !== "number" ||
      !Number.isFinite(account.balance)
    ) {
      continue
    }

    const currency = account.currency?.toUpperCase() ?? "UNKNOWN"
    const key = `${bank}:${currency}`

    const current = groupedBalances.get(key) ?? {
      bank,
      currency,
      balance: 0,
      accountCount: 0,
    }

    current.balance += account.balance
    current.accountCount += 1

    groupedBalances.set(key, current)
  }

  const balances = [...groupedBalances.values()].sort((a, b) => {
    if (a.bank !== b.bank) {
      return a.bank.localeCompare(b.bank)
    }

    return a.currency.localeCompare(b.currency)
  })

  return (
    <Card className="shadow-none">
      <CardHeader>
        <CardTitle className="flex items-center gap-2 text-base">
          <WalletCards className="size-5 text-primary" />
          Hesap bakiyeleri
        </CardTitle>

        <CardDescription>
          Bank A ve Bank B hesaplarının bakiyeleri, banka ve para
          birimine göre ayrı ayrı gösterilir.
        </CardDescription>
      </CardHeader>

      <CardContent className="space-y-4">
        {balances.length === 0 ? (
          <p className="text-sm text-muted-foreground">
            Görüntülenebilir bakiye bulunmuyor.
          </p>
        ) : (
          <div className="grid gap-3 sm:grid-cols-2">
            {balances.map((item) => (
              <div
                key={`${item.bank}-${item.currency}`}
                className="rounded-xl bg-muted/40 p-4"
              >
                <div className="flex items-center justify-between gap-2">
                  <p className="text-xs font-medium text-muted-foreground">
                    {item.bank === "BANK_A" ? "Bank A" : "Bank B"}
                  </p>

                  <span className="rounded-full bg-background px-2 py-1 text-xs font-medium">
                    {item.currency === "UNKNOWN"
                      ? "Bilinmiyor"
                      : item.currency}
                  </span>
                </div>

                <p className="mt-3 text-xl font-semibold tabular-nums">
                  {formatMoney(
                    item.balance,
                    item.currency === "UNKNOWN"
                      ? undefined
                      : item.currency,
                  )}
                </p>

                <p className="mt-1 text-xs text-muted-foreground">
                  {formatCount(item.accountCount)} hesap
                </p>
              </div>
            ))}
          </div>
        )}

        {bankAError !== undefined && (
          <p className="text-xs leading-5 text-destructive">
            Bank A hesap bilgileri alınamadı:{" "}
            {getApiErrorMessage(bankAError)}
          </p>
        )}

        {bankBError !== undefined && (
          <p className="text-xs leading-5 text-destructive">
            Bank B hesap bilgileri alınamadı:{" "}
            {getApiErrorMessage(bankBError)}
          </p>
        )}

        {bankATotalElements > bankAAccounts.length && (
          <p className="text-xs text-muted-foreground">
            Bank A bakiyesi ilk {bankAAccounts.length} hesap üzerinden
            hesaplandı.
          </p>
        )}

        {bankBTotalElements > bankBAccounts.length && (
          <p className="text-xs text-muted-foreground">
            Bank B bakiyesi ilk {bankBAccounts.length} hesap üzerinden
            hesaplandı.
          </p>
        )}

        <Button
          variant="outline"
          size="sm"
          className="w-full"
          render={<Link to="/accounts" />}
        >
          Tüm Hesaplarım
          <ArrowUpRight className="size-4" />
        </Button>
      </CardContent>
    </Card>
  )
}

function SummaryCard({
  title,
  value,
  description,
  icon: Icon,
}: {
  title: string
  value: string
  description: string
  icon: LucideIcon
}) {
  return (
    <Card className="shadow-none">
      <CardContent className="flex items-start justify-between gap-4">
        <div className="min-w-0 space-y-2">
          <p className="text-sm font-medium text-muted-foreground">
            {title}
          </p>

          <p className="text-3xl font-semibold tracking-tight tabular-nums">
            {value}
          </p>

          <p className="text-xs leading-5 text-muted-foreground">
            {description}
          </p>
        </div>

        <div className="flex size-10 shrink-0 items-center justify-center rounded-xl bg-primary/10 text-primary">
          <Icon className="size-5" />
        </div>
      </CardContent>
    </Card>
  )
}

function RecentTransferCard({
  transfer,
}: {
  transfer: TransferResponse
}) {
  const status = getStatusPresentation(transfer.status)
  const date =
    transfer.createdAt ??
    transfer.startedAt ??
    transfer.updatedAt

  return (
    <div className="flex flex-col gap-3 rounded-xl border border-border bg-card p-4 sm:flex-row sm:items-center sm:justify-between">
      <div className="flex min-w-0 items-start gap-3">
        <div className="flex size-9 shrink-0 items-center justify-center rounded-lg bg-primary/10 text-primary">
          <ArrowUpRight className="size-4" />
        </div>

        <div className="min-w-0">
          <p className="text-sm font-medium">
            Bank A → Bank B transferi
          </p>

          <p className="mt-1 text-xs text-muted-foreground">
            {formatDate(date)}
          </p>

          <p
            className="mt-1 break-all font-mono text-xs text-muted-foreground"
            title={transfer.transferId}
          >
            {getShortId(transfer.transferId)}
          </p>
        </div>
      </div>

      <div className="flex items-center justify-between gap-3 sm:flex-col sm:items-end">
        <span
          className={`w-fit rounded-full px-2.5 py-1 text-xs font-medium ${status.className}`}
        >
          {status.label}
        </span>

        <p className="text-sm font-semibold tabular-nums">
          {formatMoney(transfer.amount, transfer.currency)}
        </p>
      </div>
    </div>
  )
}

function CustomerOverviewPage() {
  const { user } = useAuth()

  const accountsQuery = useAccounts(0, ACCOUNT_PAGE_SIZE)
  const bankBAccountsQuery = useBankBAccounts(0, ACCOUNT_PAGE_SIZE)
  const transfersQuery = useTransfers(0, TRANSFER_PAGE_SIZE)

  const accounts = accountsQuery.data?.content ?? []
  const bankBAccounts = bankBAccountsQuery.data?.content ?? []

  const totalBankAAccounts =
    accountsQuery.data?.totalElements ?? 0

  const totalBankBAccounts =
    bankBAccountsQuery.data?.totalElements ?? 0

  const totalAccounts =
    totalBankAAccounts + totalBankBAccounts

  const transfers = transfersQuery.data?.content ?? []

  const totalTransfers =
    transfersQuery.data?.totalElements ?? 0

  const inProgressCount = transfers.filter(
    (transfer) => !isTerminalStatus(transfer.status),
  ).length

  const recentTransfers = transfers.slice(
    0,
    RECENT_TRANSFER_COUNT,
  )

  const accountQueriesPending =
    accountsQuery.isPending || bankBAccountsQuery.isPending

  const hasAnyAccountError =
    accountsQuery.isError || bankBAccountsQuery.isError

  const allAccountQueriesFailed =
    accountsQuery.isError && bankBAccountsQuery.isError

  const combinedAccountError =
    accountsQuery.error ?? bankBAccountsQuery.error

  const isInitialLoading =
    accountQueriesPending || transfersQuery.isPending

  return (
    <div className="space-y-8">
      <section className="flex flex-col justify-between gap-4 sm:flex-row sm:items-end">
        <div className="space-y-2">
          <p className="text-xs font-semibold tracking-[0.16em] text-primary">
            GENEL BAKIŞ
          </p>

          <h1 className="text-2xl font-semibold tracking-tight sm:text-3xl">
            {getGreetingName(user?.name, user?.username)}
          </h1>

          <p className="max-w-2xl text-sm leading-6 text-muted-foreground">
            Hesaplarınızı, para transferlerinizi ve işlem hareketlerinizi
            tek merkezden takip edin.
          </p>
        </div>

        <div className="flex flex-wrap gap-2">
          <Button
            variant="outline"
            size="sm"
            onClick={() => {
              void accountsQuery.refetch()
              void bankBAccountsQuery.refetch()
              void transfersQuery.refetch()
            }}
            disabled={
              accountsQuery.isFetching ||
              bankBAccountsQuery.isFetching ||
              transfersQuery.isFetching
            }
          >
            <RefreshCw
              className={`size-4 ${accountsQuery.isFetching || bankBAccountsQuery.isFetching || transfersQuery.isFetching ? "animate-spin" : ""}`}
            />
            Yenile
          </Button>

          <Button
            size="lg"
            className="shrink-0"
            render={<Link to="/transfers/new" />}
          >
            <ArrowLeftRight className="size-4" />
            Yeni Transfer
            <ArrowUpRight className="size-4" />
          </Button>
        </div>
      </section>

      <section
        aria-label="Finansal özet"
        className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3"
      >
        <SummaryCard
          title="Toplam hesap"
          value={
            accountQueriesPending
              ? "…"
              : hasAnyAccountError
                ? "—"
                : formatCount(totalAccounts)
          }
          description={
            hasAnyAccountError
              ? "Banka hesap bilgilerinin bir bölümü alınamadı"
              : "Bank A ve Bank B hesaplarınız"
          }
          icon={WalletCards}
        />

        <SummaryCard
          title="Toplam transfer"
          value={
            transfersQuery.isPending
              ? "…"
              : transfersQuery.isError
                ? "—"
                : formatCount(totalTransfers)
          }
          description="Oluşturduğunuz tüm transferler"
          icon={ArrowLeftRight}
        />

        <SummaryCard
          title="Devam eden işlemler"
          value={
            transfersQuery.isPending
              ? "…"
              : transfersQuery.isError
                ? "—"
                : formatCount(inProgressCount)
          }
          description={`Son ${TRANSFER_PAGE_SIZE} transfer içindeki aktif Saga işlemleri`}
          icon={Clock3}
        />
      </section>

      <section className="grid gap-4 xl:grid-cols-[minmax(0,1.1fr)_minmax(0,0.9fr)]">
        {accountQueriesPending ? (
          <Card className="shadow-none">
            <CardContent className="flex min-h-52 items-center justify-center gap-3">
              <RefreshCw className="size-4 animate-spin text-muted-foreground" />
              <p className="text-sm text-muted-foreground">
                Hesap bakiyeleri yükleniyor...
              </p>
            </CardContent>
          </Card>
        ) : allAccountQueriesFailed ? (
          <Card className="border-destructive/30 shadow-none">
            <CardContent className="flex min-h-52 flex-col items-center justify-center px-6 py-8 text-center">
              <AlertCircle className="mb-3 size-7 text-destructive" />

              <p className="text-sm font-semibold">
                Hesap bilgileri yüklenemedi
              </p>

              <p className="mt-2 text-xs leading-5 text-muted-foreground">
                {getApiErrorMessage(combinedAccountError)}
              </p>

              <Button
                className="mt-4"
                size="sm"
                variant="outline"
                onClick={() => {
                  void accountsQuery.refetch()
                  void bankBAccountsQuery.refetch()
                }}
                disabled={
                  accountsQuery.isFetching ||
                  bankBAccountsQuery.isFetching
                }
              >
                Tekrar Dene
              </Button>
            </CardContent>
          </Card>
        ) : (
          <AccountBalanceCard
            bankAAccounts={accounts}
            bankBAccounts={bankBAccounts}
            bankATotalElements={totalBankAAccounts}
            bankBTotalElements={totalBankBAccounts}
            bankAError={
              accountsQuery.isError
                ? accountsQuery.error
                : undefined
            }
            bankBError={
              bankBAccountsQuery.isError
                ? bankBAccountsQuery.error
                : undefined
            }
          />
        )}

        <Card className="shadow-none">
          <CardHeader>
            <CardTitle className="flex items-center gap-2 text-base">
              <Activity className="size-5 text-primary" />
              Hızlı Erişim
            </CardTitle>

            <CardDescription>
              Sık kullanılan işlem alanlarına geçiş yapın.
            </CardDescription>
          </CardHeader>

          <CardContent className="space-y-3">
            <Link
              to="/transfers/new"
              className="group flex items-center gap-3 rounded-xl border border-border p-3 transition-colors hover:bg-muted/60"
            >
              <div className="flex size-10 shrink-0 items-center justify-center rounded-lg bg-primary/10 text-primary">
                <ArrowLeftRight className="size-5" />
              </div>

              <div className="min-w-0 flex-1">
                <p className="text-sm font-medium">
                  Para Transferi
                </p>

                <p className="mt-0.5 text-xs text-muted-foreground">
                  Yeni bir transfer oluşturun.
                </p>
              </div>

              <ArrowUpRight className="size-4 shrink-0 text-muted-foreground transition-transform group-hover:-translate-y-0.5 group-hover:translate-x-0.5" />
            </Link>

            <Link
              to="/accounts"
              className="group flex items-center gap-3 rounded-xl border border-border p-3 transition-colors hover:bg-muted/60"
            >
              <div className="flex size-10 shrink-0 items-center justify-center rounded-lg bg-primary/10 text-primary">
                <WalletCards className="size-5" />
              </div>

              <div className="min-w-0 flex-1">
                <p className="text-sm font-medium">
                  Hesaplarım
                </p>

                <p className="mt-0.5 text-xs text-muted-foreground">
                  Hesap bakiyelerinizi ve hareketlerinizi inceleyin.
                </p>
              </div>

              <ArrowUpRight className="size-4 shrink-0 text-muted-foreground transition-transform group-hover:-translate-y-0.5 group-hover:translate-x-0.5" />
            </Link>

            <Link
              to="/transfers"
              className="group flex items-center gap-3 rounded-xl border border-border p-3 transition-colors hover:bg-muted/60"
            >
              <div className="flex size-10 shrink-0 items-center justify-center rounded-lg bg-primary/10 text-primary">
                <CalendarClock className="size-5" />
              </div>

              <div className="min-w-0 flex-1">
                <p className="text-sm font-medium">
                  İşlem Geçmişi
                </p>

                <p className="mt-0.5 text-xs text-muted-foreground">
                  Tüm transferlerinizi görüntüleyin.
                </p>
              </div>

              <ArrowUpRight className="size-4 shrink-0 text-muted-foreground transition-transform group-hover:-translate-y-0.5 group-hover:translate-x-0.5" />
            </Link>
          </CardContent>
        </Card>
      </section>

      <TransferActivitySection />

      <section className="space-y-4">
        <div className="flex flex-col justify-between gap-2 sm:flex-row sm:items-end">
          <div>
            <h2 className="text-base font-semibold">
              Son İşlemler
            </h2>

            <p className="mt-1 text-xs text-muted-foreground">
              En son oluşturduğunuz transferler ve güncel durumları.
            </p>
          </div>

          <Button
            size="sm"
            variant="outline"
            render={<Link to="/transfers" />}
          >
            Tümünü Gör
            <ArrowUpRight className="size-4" />
          </Button>
        </div>

        {transfersQuery.isPending ? (
          <Card className="shadow-none">
            <CardContent className="flex min-h-44 items-center justify-center gap-3">
              <RefreshCw className="size-4 animate-spin text-muted-foreground" />
              <p className="text-sm text-muted-foreground">
                Transfer geçmişi yükleniyor...
              </p>
            </CardContent>
          </Card>
        ) : transfersQuery.isError ? (
          <Card className="border-destructive/30 shadow-none">
            <CardContent className="flex min-h-44 flex-col items-center justify-center px-6 py-8 text-center">
              <AlertCircle className="mb-3 size-7 text-destructive" />

              <p className="text-sm font-semibold">
                Transfer geçmişi yüklenemedi
              </p>

              <p className="mt-2 text-xs leading-5 text-muted-foreground">
                {getApiErrorMessage(transfersQuery.error)}
              </p>

              <Button
                className="mt-4"
                size="sm"
                variant="outline"
                onClick={() => void transfersQuery.refetch()}
                disabled={transfersQuery.isFetching}
              >
                Tekrar Dene
              </Button>
            </CardContent>
          </Card>
        ) : recentTransfers.length === 0 ? (
          <Card className="border-dashed shadow-none">
            <CardContent className="flex min-h-52 flex-col items-center justify-center px-6 py-8 text-center">
              <CalendarClock className="mb-3 size-8 text-muted-foreground" />

              <p className="text-sm font-semibold">
                Henüz transfer işleminiz bulunmuyor
              </p>

              <p className="mt-1 max-w-md text-xs leading-5 text-muted-foreground">
                Oluşturduğunuz transferler burada görüntülenecek.
              </p>

              <Button
                className="mt-4"
                size="sm"
                render={<Link to="/transfers/new" />}
              >
                <ArrowLeftRight className="size-4" />
                İlk Transferinizi Oluşturun
              </Button>
            </CardContent>
          </Card>
        ) : (
          <div className="space-y-3">
            {transfersQuery.isRefetchError && (
              <div
                role="status"
                className="rounded-lg border border-amber-500/30 bg-amber-500/5 p-3 text-xs text-muted-foreground"
              >
                Transfer durumu güncellenemedi. Son başarılı sorgudan
                alınan veriler gösteriliyor.
              </div>
            )}

            {recentTransfers.map((transfer, index) => (
              <RecentTransferCard
                key={
                  transfer.transferId ??
                  `${transfer.correlationId ?? "transfer"}-${index}`
                }
                transfer={transfer}
              />
            ))}
          </div>
        )}
      </section>

      {isInitialLoading && (
        <p className="text-center text-xs text-muted-foreground">
          Finansal bilgileriniz hazırlanıyor...
        </p>
      )}
    </div>
  )
}

function OperationsOverviewPage() {
  const [rangeDays, setRangeDays] = useState(30)

  const today = getIstanbulBusinessDate()
  const fromDate = shiftBusinessDate(today, -(rangeDays - 1))

  const summaryQuery = useReconciliationDailySummary({
    fromDate,
    toDate: today,
  })

  const summary = summaryQuery.data
  const dailyItems = summary?.daily ?? []

  const hasScoringWarning =
    (summary?.incompleteAnomalyScoringDays ?? 0) > 0 ||
    (summary?.anomalyScoringFailedCount ?? 0) > 0

  return (
    <div className="space-y-8">
      <section className="flex flex-col justify-between gap-4 sm:flex-row sm:items-end">
        <div className="space-y-2">
          <p className="text-xs font-semibold tracking-[0.16em] text-primary">
            OPERASYON
          </p>

          <h1 className="text-2xl font-semibold tracking-tight sm:text-3xl">
            Operasyon çalışma alanı
          </h1>

          <p className="max-w-3xl text-sm leading-6 text-muted-foreground">
            Dağıtık para transferi altyapısının mutabakat
            performansını, tespit edilen tutarsızlıkları ve
            anomali değerlendirme süreçlerini takip edin.
          </p>
        </div>

        <Button
          variant="outline"
          size="sm"
          onClick={() => void summaryQuery.refetch()}
          disabled={summaryQuery.isFetching}
        >
          <RefreshCw
            className={`size-4 ${
              summaryQuery.isFetching ? "animate-spin" : ""
            }`}
          />
          Verileri Yenile
        </Button>
      </section>

      <section className="space-y-4">
        <div className="flex flex-col justify-between gap-3 sm:flex-row sm:items-center">
          <div>
            <h2 className="text-base font-semibold">
              Mutabakat performansı
            </h2>

            <p className="mt-1 text-xs text-muted-foreground">
              {formatBusinessDate(fromDate)}
              {" – "}
              {formatBusinessDate(today)}
              {" · "}
              Günlük son başarılı mutabakat sonuçları
            </p>
          </div>

          <div className="flex flex-wrap gap-2">
            {OPERATIONS_RANGE_PRESETS.map((preset) => (
              <Button
                key={preset.days}
                size="sm"
                variant={
                  rangeDays === preset.days
                    ? "default"
                    : "outline"
                }
                onClick={() => setRangeDays(preset.days)}
                disabled={summaryQuery.isFetching}
              >
                {preset.label}
              </Button>
            ))}
          </div>
        </div>

        {summaryQuery.isPending ? (
          <Card className="shadow-none">
            <CardContent className="flex min-h-48 items-center justify-center gap-3">
              <RefreshCw className="size-5 animate-spin text-muted-foreground" />

              <p className="text-sm text-muted-foreground">
                Mutabakat verileri yükleniyor...
              </p>
            </CardContent>
          </Card>
        ) : summaryQuery.isError && !summary ? (
          <Card className="border-destructive/30 shadow-none">
            <CardContent className="flex min-h-48 flex-col items-center justify-center px-6 py-8 text-center">
              <AlertCircle className="mb-3 size-7 text-destructive" />

              <p className="text-sm font-semibold">
                Mutabakat verileri yüklenemedi
              </p>

              <p className="mt-2 max-w-lg text-xs leading-5 text-muted-foreground">
                {getApiErrorMessage(summaryQuery.error)}
              </p>

              <Button
                className="mt-4"
                size="sm"
                variant="outline"
                onClick={() => void summaryQuery.refetch()}
                disabled={summaryQuery.isFetching}
              >
                Tekrar Dene
              </Button>
            </CardContent>
          </Card>
        ) : summary ? (
          <div className="space-y-4">
            {summaryQuery.isRefetchError && (
              <div
                role="status"
                className="rounded-lg border border-amber-500/30 bg-amber-500/5 p-3 text-xs text-muted-foreground"
              >
                Güncel veriler alınamadı. Son başarılı sorgudaki
                sonuçlar gösterilmeye devam ediyor.
              </div>
            )}

            <section
              aria-label="Mutabakat performans özeti"
              className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4"
            >
              <SummaryCard
                title="Tamamlanan gün"
                value={formatCount(summary.completedDays ?? 0)}
                description="Başarılı mutabakat bulunan iş günü"
                icon={CalendarClock}
              />

              <SummaryCard
                title="İncelenen transfer"
                value={formatCount(summary.transfersChecked ?? 0)}
                description="Günlük son başarılı çalışmalardaki toplam"
                icon={ArrowLeftRight}
              />

              <SummaryCard
                title="Mutabakat farkı"
                value={formatCount(summary.discrepanciesFound ?? 0)}
                description="Tespit edilen tutarsızlık sayısı"
                icon={AlertCircle}
              />

              <SummaryCard
                title="Anomali"
                value={formatCount(summary.anomaliesFound ?? 0)}
                description="Model tarafından anomali işaretlenen transfer"
                icon={ShieldAlert}
              />
            </section>

            {hasScoringWarning && (
              <div
                role="status"
                className="flex items-start gap-3 rounded-xl border border-amber-500/30 bg-amber-500/5 p-4"
              >
                <AlertCircle className="mt-0.5 size-5 shrink-0 text-amber-700" />

                <div className="space-y-1">
                  <p className="text-sm font-semibold">
                    Anomali puanlamasında eksik sonuçlar var
                  </p>

                  <p className="text-xs leading-5 text-muted-foreground">
                    {formatCount(
                      summary.incompleteAnomalyScoringDays ?? 0,
                    )}
                    {" "}günde kısmi veya kullanılamayan puanlama
                    durumu bulunuyor. Başarısız puanlama denemesi:
                    {" "}
                    {formatCount(
                      summary.anomalyScoringFailedCount ?? 0,
                    )}.
                    Bu nedenle anomali sayıları eksik olabilir.
                  </p>
                </div>
              </div>
            )}

            {dailyItems.length > 0 ? (
              <DailyMetricsCharts
                items={dailyItems}
                fromDate={fromDate}
                toDate={today}
              />
            ) : (
              <Card className="border-dashed shadow-none">
                <CardContent className="flex min-h-52 flex-col items-center justify-center px-6 py-8 text-center">
                  <CalendarClock className="mb-3 size-8 text-muted-foreground" />

                  <p className="text-sm font-semibold">
                    Bu dönemde başarılı mutabakat bulunamadı
                  </p>

                  <p className="mt-1 max-w-lg text-xs leading-5 text-muted-foreground">
                    Seçilen tarih aralığında grafik oluşturulabilecek
                    tamamlanmış bir günlük mutabakat sonucu yok.
                    Başarısız ve devam eden çalışmaları rapor
                    sayfasındaki çalışma geçmişinden inceleyebilirsiniz.
                  </p>

                  <Button
                    className="mt-4"
                    size="sm"
                    variant="outline"
                    render={<Link to="/operations/reports" />}
                  >
                    Çalışma Geçmişini Aç
                    <ArrowUpRight className="size-4" />
                  </Button>
                </CardContent>
              </Card>
            )}

            <p className="text-[11px] leading-5 text-muted-foreground">
              Özet ve grafikler, her iş günü için yalnızca en son
              başarılı mutabakat çalışmasını içerir. Tekrarlanan,
              başarısız veya devam eden bütün çalışmalar için
              Mutabakat Raporları sayfasını kullanın.
            </p>
          </div>
        ) : null}
      </section>

      <section className="space-y-3">
        <div>
          <h2 className="text-base font-semibold">
            Operasyon modülleri
          </h2>

          <p className="mt-1 text-xs text-muted-foreground">
            Mutabakat, anomali ve geçmiş çalışma kayıtlarına erişin.
          </p>
        </div>

        <div className="grid gap-4 xl:grid-cols-3">
          <Card className="shadow-none">
            <CardHeader>
              <div className="mb-2 flex size-11 items-center justify-center rounded-xl bg-primary/10 text-primary">
                <Activity className="size-5" />
              </div>

              <CardTitle>Mutabakat Merkezi</CardTitle>

              <CardDescription>
                Transfer kayıtlarını ve iki banka sistemindeki ledger
                hareketlerini belirli bir iş günü için karşılaştırın.
              </CardDescription>
            </CardHeader>

            <CardContent className="space-y-4">
              <div className="space-y-2 text-sm text-muted-foreground">
                <div className="flex items-center gap-2">
                  <CheckCircle2 className="size-4 text-primary" />
                  Kural tabanlı tutarsızlık kontrolleri
                </div>

                <div className="flex items-center gap-2">
                  <CheckCircle2 className="size-4 text-primary" />
                  Bank A ve Bank B ledger karşılaştırması
                </div>

                <div className="flex items-center gap-2">
                  <CheckCircle2 className="size-4 text-primary" />
                  Mutabakat koşusu ve sonuç ayrıntıları
                </div>
              </div>

              <Button
                className="w-full"
                render={<Link to="/operations/reconciliation" />}
              >
                Mutabakat Merkezini Aç
                <ArrowUpRight className="size-4" />
              </Button>
            </CardContent>
          </Card>

          <Card className="shadow-none">
            <CardHeader>
              <div className="mb-2 flex size-11 items-center justify-center rounded-xl bg-amber-500/10 text-amber-800">
                <ShieldAlert className="size-5" />
              </div>

              <CardTitle>Anomali İzleme</CardTitle>

              <CardDescription>
                Mutabakat çalışmaları sırasında makine öğrenmesi
                tarafından skorlanan transferleri inceleyin.
              </CardDescription>
            </CardHeader>

            <CardContent className="space-y-4">
              <div className="space-y-2 text-sm text-muted-foreground">
                <div className="flex items-center gap-2">
                  <CheckCircle2 className="size-4 text-primary" />
                  Anomali ve normal sınıflandırmaları
                </div>

                <div className="flex items-center gap-2">
                  <CheckCircle2 className="size-4 text-primary" />
                  Model sürümleri ve istatistiksel skorlar
                </div>

                <div className="flex items-center gap-2">
                  <CheckCircle2 className="size-4 text-primary" />
                  Çalışma bazlı anomali sonuçları
                </div>
              </div>

              <Button
                className="w-full"
                variant="outline"
                render={<Link to="/operations/anomalies" />}
              >
                Anomali İzlemeyi Aç
                <ArrowUpRight className="size-4" />
              </Button>
            </CardContent>
          </Card>

          <Card className="shadow-none">
            <CardHeader>
              <div className="mb-2 flex size-11 items-center justify-center rounded-xl bg-primary/10 text-primary">
                <CalendarClock className="size-5" />
              </div>

              <CardTitle>Mutabakat Raporları</CardTitle>

              <CardDescription>
                Tarih aralığına göre günlük metrikleri, anomali
                sonuçlarını ve tüm mutabakat çalışma geçmişini inceleyin.
              </CardDescription>
            </CardHeader>

            <CardContent>
              <Button
                className="w-full"
                variant="outline"
                render={<Link to="/operations/reports" />}
              >
                Raporları Görüntüle
                <ArrowUpRight className="size-4" />
              </Button>
            </CardContent>
          </Card>
        </div>
      </section>

      <Card className="shadow-none">
        <CardHeader>
          <CardTitle className="flex items-center gap-2 text-base">
            <ShieldCheck className="size-5 text-primary" />
            Operasyon akışı
          </CardTitle>

          <CardDescription>
            Mutabakat ve makine öğrenmesi değerlendirmesi birlikte
            çalışır; anomali sonuçları ilgili mutabakat koşusuna bağlıdır.
          </CardDescription>
        </CardHeader>

        <CardContent className="grid gap-4 sm:grid-cols-3">
          <div className="rounded-xl bg-muted/40 p-4">
            <p className="text-sm font-semibold">
              1. Mutabakat
            </p>

            <p className="mt-2 text-xs leading-5 text-muted-foreground">
              Transfer ve banka kayıtları karşılaştırılır.
            </p>
          </div>

          <div className="rounded-xl bg-muted/40 p-4">
            <p className="text-sm font-semibold">
              2. Anomali skorlama
            </p>

            <p className="mt-2 text-xs leading-5 text-muted-foreground">
              Uygun transferler Isolation Forest modeliyle değerlendirilir.
            </p>
          </div>

          <div className="rounded-xl bg-muted/40 p-4">
            <p className="text-sm font-semibold">
              3. Sonuç inceleme
            </p>

            <p className="mt-2 text-xs leading-5 text-muted-foreground">
              Operasyon ekibi çalışma sonuçlarını ve tespitleri inceler.
            </p>
          </div>
        </CardContent>
      </Card>
    </div>
  )
}

export function OverviewPage() {
  const { hasRole } = useAuth()

  if (hasRole("ADMIN")) {
    return <AdminOverviewPage />
  }

  if (hasRole("OPERATIONS")) {
    return <OperationsOverviewPage />
  }

  if (hasRole("CUSTOMER")) {
    return <CustomerOverviewPage />
  }

  return <AccessDeniedPage />
}