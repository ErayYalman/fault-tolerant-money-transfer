import { useState } from "react"
import {
  ArrowLeftRight,
  ArrowUpRight,
  ChevronLeft,
  ChevronRight,
  Landmark,
  Plus,
  RefreshCw,
  WalletCards,
} from "lucide-react"
import { Link } from "react-router"

import { ApiAuthenticationError, ApiError, ApiNetworkError, ApiTimeoutError } from "@/lib/api/api-error"
import { useAccounts } from "@/features/accounts/hooks/useAccounts"
import { useBankBAccounts } from "@/features/accounts/hooks/useBankBAccounts"
import type {
  AccountSummary,
  BankBAccountSummary,
} from "@/features/accounts/api/accounts.api"

import { Button } from "@/components/ui/button"
import {
  Card,
  CardContent,
  CardDescription,
  CardFooter,
  CardHeader,
  CardTitle,
} from "@/components/ui/card"
import { Skeleton } from "@/components/ui/skeleton"
import { OpenAccountSheet } from "@/features/accounts/components/open-account-sheet"

const PAGE_SIZE = 12

const API_PAGE_SIZE = 100

type BankType = "BANK_A" | "BANK_B"
type BankFilter = "ALL" | BankType

type CustomerAccount = {
  bank: BankType
  account: AccountSummary | BankBAccountSummary
}

const accountStatusLabels: Record<
  string,
  { label: string; className: string }
> = {
  ACTIVE: {
    label: "Aktif",
    className: "bg-primary/10 text-primary",
  },
  FROZEN: {
    label: "Dondurulmuş",
    className: "bg-amber-100 text-amber-800",
  },
  CLOSED: {
    label: "Kapalı",
    className: "bg-muted text-muted-foreground",
  },
}

function formatBalance(
  balance: number | undefined,
  currency: string | undefined,
): string {
  if (typeof balance !== "number" || !Number.isFinite(balance)) {
    return "—"
  }

  const normalizedCurrency = currency?.toUpperCase()

  try {
    if (!normalizedCurrency) {
      throw new Error("Currency is missing.")
    }

    return new Intl.NumberFormat("tr-TR", {
      style: "currency",
      currency: normalizedCurrency,
    }).format(balance)
  } catch {
    const formattedNumber = new Intl.NumberFormat("tr-TR", {
      minimumFractionDigits: 2,
      maximumFractionDigits: 2,
    }).format(balance)

    return [formattedNumber, normalizedCurrency].filter(Boolean).join(" ")
  }
}

function getErrorMessage(error: unknown): string {
  if (error instanceof ApiAuthenticationError) {
    return "Oturum doğrulanamadı. Yeniden giriş yaparak tekrar deneyin."
  }

  if (error instanceof ApiNetworkError) {
    return "API Gateway servisine ulaşılamadı. Servislerin çalıştığını kontrol edin."
  }

  if (error instanceof ApiTimeoutError) {
    return "Hesap bilgileri zamanında alınamadı. Tekrar deneyebilirsiniz."
  }

  if (error instanceof ApiError) {
    if (error.status === 401) {
      return "Oturumunuz doğrulanamadı. Tekrar giriş yapmanız gerekiyor."
    }

    if (error.status === 403) {
      return "Bu hesap bilgilerini görüntüleme yetkiniz bulunmuyor."
    }

    if (error.status >= 500) {
      return "Hesap servisi şu anda yanıt veremiyor. Daha sonra tekrar deneyin."
    }
  }

  return "Hesap bilgileri alınırken beklenmeyen bir hata oluştu."
}

function AccountStatus({ status }: { status: string | undefined }) {
  const presentation = status
    ? accountStatusLabels[status]
    : undefined

  const label = presentation?.label ?? status ?? "Bilinmiyor"
  const className =
    presentation?.className ?? "bg-muted text-muted-foreground"

  return (
    <span
      className={`inline-flex items-center rounded-full px-2.5 py-1 text-xs font-medium ${className}`}
    >
      {label}
    </span>
  )
}

function AccountCard({
  account,
  bank,
}: {
  account: AccountSummary | BankBAccountSummary
  bank: BankType
}) {
  const bankLabel = bank === "BANK_A" ? "Bank A" : "Bank B"

  const bankColor =
    bank === "BANK_A"
      ? "bg-primary/10 text-primary"
      : "bg-blue-100 text-blue-800"

  const bankBorder =
    bank === "BANK_A"
      ? "border-t-primary"
      : "border-t-blue-500"

  return (
    <Card
      className={`border-t-2 ${bankBorder} shadow-none transition-all duration-200 hover:-translate-y-0.5 hover:shadow-md`}
    >
      <CardHeader className="flex flex-row items-start justify-between gap-3">
        <div className="flex min-w-0 items-center gap-3">
          <div
            className={`flex size-11 shrink-0 items-center justify-center rounded-xl ${bankColor}`}
          >
            <Landmark className="size-5" />
          </div>

          <div className="min-w-0">
            <p className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">
              {bankLabel}
            </p>

            <CardTitle className="mt-1 text-sm">
              Hesap
            </CardTitle>

            <CardDescription className="mt-1 truncate font-mono text-xs">
              {account.accountNumber ?? "Hesap numarası bulunamadı"}
            </CardDescription>
          </div>
        </div>

        <AccountStatus status={account.status} />
      </CardHeader>

      <CardContent className="space-y-4">
        <div className="rounded-xl bg-muted/50 p-4">
          <div className="flex items-center justify-between gap-2">
            <p className="text-xs font-medium text-muted-foreground">
              Kullanılabilir bakiye
            </p>

            {account.currency && (
              <span className="rounded-md border border-border/70 bg-background px-2 py-1 text-[10px] font-semibold tracking-wide text-muted-foreground">
                {account.currency.toUpperCase()}
              </span>
            )}
          </div>

          <p className="mt-3 break-words text-2xl font-semibold tracking-tight tabular-nums">
            {formatBalance(account.balance, account.currency)}
          </p>
        </div>

        <div className="flex min-w-0 items-center justify-between gap-3 text-xs">
          <span className="shrink-0 text-muted-foreground">
            Hesap kimliği
          </span>

          <span
            className="truncate font-mono text-muted-foreground"
            title={account.accountId}
          >
            {account.accountId
              ? `${account.accountId.slice(0, 8)}…`
              : "—"}
          </span>
        </div>
      </CardContent>

      <CardFooter className="justify-end border-t border-border/70 bg-transparent">
        {account.accountId ? (
          <Button
            size="sm"
            variant="ghost"
            render={
              <Link
                to={`/accounts/${encodeURIComponent(account.accountId)}/ledger?bank=${bank === "BANK_A" ? "bank-a" : "bank-b"}`}
                state={{
                  accountNumber: account.accountNumber,
                  currency: account.currency,
                }}
              />
            }
          >
            Hesap hareketleri
            <ArrowUpRight className="size-4" />
          </Button>
        ) : (
          <Button size="sm" variant="ghost" disabled>
            Hesap kimliği bulunamadı
          </Button>
        )}
      </CardFooter>
    </Card>
  )
}

function AccountLoadingState() {
  return (
    <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
      {Array.from({ length: 6 }, (_, index) => (
        <Card key={index} className="shadow-none">
          <CardContent className="space-y-5 pt-5">
            <div className="flex items-center gap-3">
              <Skeleton className="size-10 rounded-xl" />

              <div className="flex-1 space-y-2">
                <Skeleton className="h-4 w-32" />
                <Skeleton className="h-3 w-24" />
              </div>
            </div>

            <div className="space-y-2 pt-3">
              <Skeleton className="h-3 w-28" />
              <Skeleton className="h-8 w-40" />
            </div>

            <Skeleton className="h-3 w-full" />
          </CardContent>
        </Card>
      ))}
    </div>
  )
}

export function AccountsPage() {
  const [page, setPage] = useState(0)
  const [selectedBank, setSelectedBank] = useState<BankFilter>("ALL")
  const [isOpenAccountSheetOpen, setIsOpenAccountSheetOpen] =
    useState(false)

  const accountsQuery = useAccounts(0, API_PAGE_SIZE)
  const bankBAccountsQuery = useBankBAccounts(0, API_PAGE_SIZE)

  const bankAAccounts = accountsQuery.data?.content ?? []
  const bankBAccounts = bankBAccountsQuery.data?.content ?? []

  const totalBankAAccounts =
    accountsQuery.data?.totalElements ?? bankAAccounts.length

  const totalBankBAccounts =
    bankBAccountsQuery.data?.totalElements ?? bankBAccounts.length

  const allAccounts: CustomerAccount[] = [
    ...bankAAccounts.map((account) => ({
      bank: "BANK_A" as const,
      account,
    })),
    ...bankBAccounts.map((account) => ({
      bank: "BANK_B" as const,
      account,
    })),
  ].sort((first, second) => {
    if (first.bank !== second.bank) {
      return first.bank === "BANK_A" ? -1 : 1
    }

    return (first.account.accountNumber ?? "").localeCompare(
      second.account.accountNumber ?? "",
      "tr",
    )
  })

  const filteredAccounts =
    selectedBank === "ALL"
      ? allAccounts
      : allAccounts.filter((item) => item.bank === selectedBank)

  const totalElements =
    selectedBank === "BANK_A"
      ? totalBankAAccounts
      : selectedBank === "BANK_B"
        ? totalBankBAccounts
        : totalBankAAccounts + totalBankBAccounts

  const totalPages = Math.ceil(filteredAccounts.length / PAGE_SIZE)

  const visibleAccounts = filteredAccounts.slice(
    page * PAGE_SIZE,
    (page + 1) * PAGE_SIZE,
  )

  const isFetching =
    accountsQuery.isFetching || bankBAccountsQuery.isFetching

  const isPending =
    accountsQuery.isPending || bankBAccountsQuery.isPending

  function selectBank(bank: BankFilter) {
    setSelectedBank(bank)
    setPage(0)
  }

  function refreshAccounts() {
    void accountsQuery.refetch()
    void bankBAccountsQuery.refetch()
  }

  return (
    <div className="space-y-8">
      <section className="flex flex-col justify-between gap-4 sm:flex-row sm:items-end">
        <div className="space-y-2">
          <p className="text-xs font-semibold tracking-[0.16em] text-primary">
            HESAPLAR
          </p>

          <h1 className="text-2xl font-semibold tracking-tight sm:text-3xl">
            Hesaplarım
          </h1>

          <p className="max-w-2xl text-sm leading-6 text-muted-foreground">
            Bank A ve Bank B hesaplarınızı, güncel bakiyelerinizi ve
            hesap hareketlerinizi tek yerden görüntüleyin.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <Button
            size="sm"
            onClick={() => setIsOpenAccountSheetOpen(true)}
          >
            <Plus className="size-4" />
            Yeni Hesap Aç
          </Button>

          <Button
            variant="outline"
            size="sm"
            render={<Link to="/accounts/internal-transfer" />}
          >
            <ArrowLeftRight className="size-4" />
            Hesaplar Arası Transfer
          </Button>

          <Button
            variant="outline"
            size="sm"
            onClick={refreshAccounts}
            disabled={isFetching}
          >
            <RefreshCw
              className={`size-4 ${isFetching ? "animate-spin" : ""}`}
            />
            Yenile
          </Button>
        </div>
      </section>

      {accountsQuery.isError && (
        <Card className="border-destructive/30 shadow-none">
          <CardContent className="flex items-center justify-between gap-4 py-4">
            <div>
              <p className="text-sm font-semibold">
                Bank A hesapları yüklenemedi
              </p>

              <p className="mt-1 text-sm text-muted-foreground">
                {getErrorMessage(accountsQuery.error)}
              </p>
            </div>

            <Button
              size="sm"
              variant="outline"
              onClick={() => void accountsQuery.refetch()}
              disabled={accountsQuery.isFetching}
            >
              Tekrar dene
            </Button>
          </CardContent>
        </Card>
      )}

      {bankBAccountsQuery.isError && (
        <Card className="border-destructive/30 shadow-none">
          <CardContent className="flex items-center justify-between gap-4 py-4">
            <div>
              <p className="text-sm font-semibold">
                Bank B hesapları yüklenemedi
              </p>

              <p className="mt-1 text-sm text-muted-foreground">
                {getErrorMessage(bankBAccountsQuery.error)}
              </p>
            </div>

            <Button
              size="sm"
              variant="outline"
              onClick={() => void bankBAccountsQuery.refetch()}
              disabled={bankBAccountsQuery.isFetching}
            >
              Tekrar dene
            </Button>
          </CardContent>
        </Card>
      )}

      {isPending ? (
        <AccountLoadingState />
      ) : (
        <>
          <section className="grid gap-4 sm:grid-cols-2">
            <Card className="shadow-none">
              <CardContent className="flex items-center gap-4">
                <div className="flex size-11 items-center justify-center rounded-xl bg-primary/10 text-primary">
                  <WalletCards className="size-5" />
                </div>

                <div>
                  <p className="text-sm text-muted-foreground">
                    Toplam hesap
                  </p>

                  <p className="mt-1 text-2xl font-semibold tabular-nums">
                    {totalBankAAccounts + totalBankBAccounts}
                  </p>

                  <p className="mt-1 text-xs text-muted-foreground">
                    Her iki bankadaki hesaplar
                  </p>
                </div>
              </CardContent>
            </Card>

            <Card className="shadow-none">
              <CardContent className="flex items-center gap-4">
                <div className="flex size-11 items-center justify-center rounded-xl bg-muted text-muted-foreground">
                  <Landmark className="size-5" />
                </div>

                <div>
                  <p className="text-sm text-muted-foreground">
                    Görüntülenen hesap
                  </p>

                  <p className="mt-1 text-2xl font-semibold tabular-nums">
                    {visibleAccounts.length}
                  </p>

                  <p className="mt-1 text-xs text-muted-foreground">
                    {totalElements} kayıt · Seçili banka filtresi
                  </p>
                </div>
              </CardContent>
            </Card>
          </section>

          <section className="flex flex-wrap items-center gap-2">
            <Button
              size="sm"
              variant={selectedBank === "ALL" ? "default" : "outline"}
              onClick={() => selectBank("ALL")}
            >
              Tüm bankalar
            </Button>

            <Button
              size="sm"
              variant={selectedBank === "BANK_A" ? "default" : "outline"}
              onClick={() => selectBank("BANK_A")}
            >
              Bank A
              <span className="ml-1 opacity-70">
                ({totalBankAAccounts})
              </span>
            </Button>

            <Button
              size="sm"
              variant={selectedBank === "BANK_B" ? "default" : "outline"}
              onClick={() => selectBank("BANK_B")}
            >
              Bank B
              <span className="ml-1 opacity-70">
                ({totalBankBAccounts})
              </span>
            </Button>
          </section>

          {(totalBankAAccounts > bankAAccounts.length ||
            totalBankBAccounts > bankBAccounts.length) && (
            <p className="text-xs leading-5 text-muted-foreground">
              Her banka için ilk 100 hesap yüklendi. Daha fazla hesabınız
              bulunuyorsa bu ekranda yalnızca ilk 100 hesap gösterilir.
            </p>
          )}

          {visibleAccounts.length === 0 ? (
            <Card className="border-dashed shadow-none">
              <CardContent className="flex min-h-72 flex-col items-center justify-center px-6 py-12 text-center">
                <div className="mb-4 flex size-12 items-center justify-center rounded-xl bg-primary/10 text-primary">
                  <WalletCards className="size-6" />
                </div>

                <h2 className="text-base font-semibold">
                  {selectedBank === "ALL"
                    ? "Henüz hesabınız bulunmuyor"
                    : `${selectedBank === "BANK_A" ? "Bank A" : "Bank B"} hesabınız bulunmuyor`}
                </h2>

                <p className="mt-2 max-w-md text-sm leading-6 text-muted-foreground">
                  Seçili banka için görüntülenebilir bir hesabınız
                  bulunamadı. Hesaplar yalnızca oturum açan kullanıcıya
                  ait olduklarında listelenir.
                </p>

                <Button
                  className="mt-4"
                  onClick={() => setIsOpenAccountSheetOpen(true)}
                >
                  <Plus className="size-4" />
                  Yeni Hesap Aç
                </Button>
              </CardContent>
            </Card>
          ) : (
            <>
              <section
                aria-label="Banka hesapları"
                className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3"
              >
                {visibleAccounts.map(({ bank, account }, index) => (
                  <AccountCard
                    key={`${bank}-${account.accountId ?? account.accountNumber ?? index}`}
                    account={account}
                    bank={bank}
                  />
                ))}
              </section>

              {totalPages > 1 && (
                <div className="flex flex-col items-center justify-between gap-3 border-t border-border/70 pt-5 sm:flex-row">
                  <p className="text-xs text-muted-foreground">
                    Toplam {filteredAccounts.length} yüklenmiş hesap ·
                    Sayfa {page + 1} / {totalPages}
                  </p>

                  <div className="flex items-center gap-2">
                    <Button
                      variant="outline"
                      size="sm"
                      disabled={page === 0}
                      onClick={() =>
                        setPage((current) => Math.max(0, current - 1))
                      }
                    >
                      <ChevronLeft className="size-4" />
                      Önceki
                    </Button>

                    <Button
                      variant="outline"
                      size="sm"
                      disabled={page + 1 >= totalPages}
                      onClick={() =>
                        setPage((current) =>
                          Math.min(totalPages - 1, current + 1),
                        )
                      }
                    >
                      Sonraki
                      <ChevronRight className="size-4" />
                    </Button>
                  </div>
                </div>
              )}
            </>
          )}
        </>
      )}
      <OpenAccountSheet
        key={selectedBank}
        open={isOpenAccountSheetOpen}
        onOpenChange={setIsOpenAccountSheetOpen}
        initialBank={
          selectedBank === "BANK_B" ? "BANK_B" : "BANK_A"
        }
      />
    </div>
  )
}
