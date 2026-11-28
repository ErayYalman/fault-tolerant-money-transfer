import { useState, type FormEvent } from "react"
import {
  CheckCircle2,
  Info,
  Landmark,
  Loader2,
} from "lucide-react"

import { useAuth } from "@/app/providers/AuthProvider"
import {
  ApiAuthenticationError,
  ApiError,
  ApiNetworkError,
  ApiTimeoutError,
} from "@/lib/api/api-error"

import {
  useOpenAccount,
  type AccountBank,
  type OpenAccountVariables,
} from "@/features/accounts/hooks/useOpenAccount"

import { Button } from "@/components/ui/button"
import {
  Sheet,
  SheetContent,
  SheetDescription,
  SheetFooter,
  SheetHeader,
  SheetTitle,
} from "@/components/ui/sheet"

interface AccountOpeningSheetProps {
  open: boolean
  onOpenChange: (open: boolean) => void
  onAccountOpened: () => void
}

interface OpenedAccountInfo {
  bank: AccountBank
  accountNumber?: string
  currency: string
}

const currencies = [
  { value: "TRY", label: "Türk Lirası (TRY)" },
  { value: "USD", label: "Amerikan Doları (USD)" },
  { value: "EUR", label: "Euro (EUR)" },
] as const

const bankOptions: {
  value: AccountBank
  label: string
  description: string
}[] = [
  {
    value: "BANK_A",
    label: "Bank A",
    description: "Spring Boot bankacılık servisi",
  },
  {
    value: "BANK_B",
    label: "Bank B",
    description: "Quarkus bankacılık servisi",
  },
]

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null
}

function readPendingAttempt(
  storageKey: string,
): OpenAccountVariables | null {
  if (typeof window === "undefined") {
    return null
  }

  try {
    const serialized = window.sessionStorage.getItem(storageKey)

    if (!serialized) {
      return null
    }

    const parsed: unknown = JSON.parse(serialized)

    if (
      !isRecord(parsed) ||
      (parsed.bank !== "BANK_A" && parsed.bank !== "BANK_B") ||
      typeof parsed.currency !== "string" ||
      typeof parsed.idempotencyKey !== "string"
    ) {
      return null
    }

    return {
      bank: parsed.bank,
      currency: parsed.currency,
      idempotencyKey: parsed.idempotencyKey,
    }
  } catch {
    return null
  }
}

function savePendingAttempt(
  storageKey: string,
  attempt: OpenAccountVariables,
) {
  try {
    window.sessionStorage.setItem(
      storageKey,
      JSON.stringify(attempt),
    )
  } catch {
    // State is still retained while the current page remains mounted.
  }
}

function clearPendingAttempt(storageKey: string) {
  try {
    window.sessionStorage.removeItem(storageKey)
  } catch {
    // No action is needed when browser storage is unavailable.
  }
}

function getErrorMessage(error: unknown): string {
  if (error instanceof ApiAuthenticationError) {
    return "Oturumunuz doğrulanamadı. Yeniden giriş yapıp aynı işlemi tekrar deneyin."
  }

  if (error instanceof ApiNetworkError) {
    return "Hesap servisine ulaşılamadı. Bağlantıyı ve servislerin çalıştığını kontrol edip tekrar deneyin."
  }

  if (error instanceof ApiTimeoutError) {
    return "İstek zamanında yanıt vermedi. Hesabın açılmış olma ihtimaline karşı tekrar denemede aynı işlem anahtarını kullanacağız."
  }

  if (error instanceof ApiError) {
    if (error.status === 400) {
      return "Hesap açma isteği geçerli değil. Seçimlerinizi kontrol edin."
    }

    if (error.status === 401) {
      return "Oturumunuzun süresi dolmuş. Yeniden giriş yapıp tekrar deneyin."
    }

    if (error.status === 403) {
      return "Hesap açma yetkiniz bulunmuyor. CUSTOMER rolünüzü kontrol edin."
    }

    if (error.status === 409) {
      return "İşlem anahtarı farklı bir istek içeriğiyle kullanılmış. Aynı işlem anahtarını değiştirmeden tekrar deneyin."
    }

    if (error.status >= 500) {
      return "Hesap servisi şu anda yanıt veremiyor. İşlemin sonucunu güvenli biçimde kontrol etmek için tekrar deneyebilirsiniz."
    }
  }

  return "Hesap açılırken beklenmeyen bir hata oluştu. Aynı işlemle tekrar deneyebilirsiniz."
}

export function AccountOpeningSheet({
  open,
  onOpenChange,
  onAccountOpened,
}: AccountOpeningSheetProps) {
  const { user } = useAuth()
  const mutation = useOpenAccount()

  const storageKey =
    `account-opening-attempt:${user?.id ?? "anonymous"}`

  const [pendingAttempt, setPendingAttempt] =
    useState<OpenAccountVariables | null>(
      () => readPendingAttempt(storageKey),
    )

  const [bank, setBank] = useState<AccountBank>(
    () => pendingAttempt?.bank ?? "BANK_A",
  )

  const [currency, setCurrency] = useState(
    () => pendingAttempt?.currency ?? "TRY",
  )

  const [openedAccount, setOpenedAccount] =
    useState<OpenedAccountInfo | null>(null)

  const hasMatchingPendingAttempt =
    pendingAttempt?.bank === bank &&
    pendingAttempt.currency === currency

  function handleOpenChange(nextOpen: boolean) {
    if (!nextOpen && mutation.isPending) {
      return
    }

    if (!nextOpen && openedAccount) {
      setOpenedAccount(null)
      setPendingAttempt(null)
      setBank("BANK_A")
      setCurrency("TRY")
      mutation.reset()
    }

    onOpenChange(nextOpen)
  }

  function selectBank(nextBank: AccountBank) {
    setBank(nextBank)
    mutation.reset()
  }

  function selectCurrency(nextCurrency: string) {
    setCurrency(nextCurrency)
    mutation.reset()
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()

    if (mutation.isPending) {
      return
    }

    const attempt =
      pendingAttempt &&
      pendingAttempt.bank === bank &&
      pendingAttempt.currency === currency
        ? pendingAttempt
        : {
            bank,
            currency,
            idempotencyKey: crypto.randomUUID(),
          }

    setPendingAttempt(attempt)
    savePendingAttempt(storageKey, attempt)

    try {
      const result = await mutation.mutateAsync(attempt)

      setOpenedAccount({
        bank: attempt.bank,
        accountNumber: result.accountNumber,
        currency: result.currency ?? attempt.currency,
      })

      setPendingAttempt(null)
      clearPendingAttempt(storageKey)

      onAccountOpened()
    } catch {
      // TanStack Query stores the error in mutation.error.
      // Keeping the attempt allows a safe retry with the same key.
    }
  }

  const selectedBankLabel =
    bank === "BANK_A" ? "Bank A" : "Bank B"

  if (openedAccount) {
    return (
      <Sheet open={open} onOpenChange={handleOpenChange}>
        <SheetContent
          side="right"
          className="w-full sm:max-w-md"
        >
          <SheetHeader className="border-b px-6 py-5 pr-14">
            <SheetTitle>Hesap açıldı</SheetTitle>
            <SheetDescription>
              Yeni hesabınız başarıyla oluşturuldu.
            </SheetDescription>
          </SheetHeader>

          <div className="flex flex-1 flex-col items-center justify-center gap-5 px-6 py-8 text-center">
            <div className="flex size-16 items-center justify-center rounded-2xl bg-emerald-500/10 text-emerald-600">
              <CheckCircle2 className="size-8" />
            </div>

            <div className="space-y-2">
              <h2 className="text-lg font-semibold">
                Hesabınız kullanıma hazır
              </h2>

              <p className="text-sm leading-6 text-muted-foreground">
                {openedAccount.bank === "BANK_A" ? "Bank A" : "Bank B"}{" "}
                hesabınız başarıyla açıldı.
              </p>
            </div>

            <div className="w-full space-y-3 rounded-xl border border-border p-4 text-left">
              <div className="flex items-center justify-between gap-4">
                <span className="text-sm text-muted-foreground">
                  Banka
                </span>

                <span className="text-sm font-medium">
                  {openedAccount.bank === "BANK_A" ? "Bank A" : "Bank B"}
                </span>
              </div>

              <div className="flex items-center justify-between gap-4">
                <span className="text-sm text-muted-foreground">
                  Para birimi
                </span>

                <span className="text-sm font-medium">
                  {openedAccount.currency}
                </span>
              </div>

              <div className="space-y-1 border-t border-border pt-3">
                <p className="text-xs text-muted-foreground">
                  Hesap numarası
                </p>

                <p className="break-all font-mono text-sm font-medium">
                  {openedAccount.accountNumber ?? "Hesap açıldı"}
                </p>
              </div>
            </div>

            <p className="text-xs leading-5 text-muted-foreground">
              Güvenlik gereği hesap sıfır bakiye ile açılmıştır.
            </p>

            <Button
              className="w-full"
              onClick={() => handleOpenChange(false)}
            >
              Hesaplarıma dön
            </Button>
          </div>
        </SheetContent>
      </Sheet>
    )
  }

  return (
    <Sheet open={open} onOpenChange={handleOpenChange}>
      <SheetContent
        side="right"
        className="w-full sm:max-w-md"
        showCloseButton={!mutation.isPending}
      >
        <SheetHeader className="border-b px-6 py-5 pr-14">
          <SheetTitle>Yeni hesap aç</SheetTitle>

          <SheetDescription>
            Hesap açmak istediğiniz bankayı ve para birimini seçin.
            Her iki bankada da birden fazla hesabınız olabilir.
          </SheetDescription>
        </SheetHeader>

        <form
          onSubmit={handleSubmit}
          className="flex min-h-0 flex-1 flex-col"
        >
          <div className="flex-1 space-y-6 overflow-y-auto px-6 py-6">
            <fieldset
              disabled={mutation.isPending}
              className="space-y-3"
            >
              <legend className="text-sm font-medium">
                Banka seçimi
              </legend>

              <div
                role="radiogroup"
                aria-label="Banka seçimi"
                className="grid grid-cols-2 gap-3"
              >
                {bankOptions.map((option) => {
                  const selected = bank === option.value

                  return (
                    <button
                      key={option.value}
                      type="button"
                      role="radio"
                      aria-checked={selected}
                      onClick={() => selectBank(option.value)}
                      className={[
                        "flex min-h-28 flex-col items-start gap-2 rounded-xl border p-4 text-left transition-colors",
                        "focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/50",
                        selected
                          ? "border-primary bg-primary/5 ring-1 ring-primary/20"
                          : "border-border bg-background hover:bg-muted/50",
                      ].join(" ")}
                    >
                      <Landmark
                        className={`size-5 ${selected ? "text-primary" : "text-muted-foreground"}`}
                      />

                      <span className="text-sm font-semibold">
                        {option.label}
                      </span>

                      <span className="text-xs leading-5 text-muted-foreground">
                        {option.description}
                      </span>
                    </button>
                  )
                })}
              </div>
            </fieldset>

            <div className="space-y-2">
              <label
                htmlFor="account-opening-currency"
                className="text-sm font-medium"
              >
                Para birimi
              </label>

              <select
                id="account-opening-currency"
                value={currency}
                disabled={mutation.isPending}
                onChange={(event) => selectCurrency(event.target.value)}
                className="h-10 w-full rounded-lg border border-input bg-background px-3 text-sm outline-none transition-colors focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50 disabled:cursor-not-allowed disabled:opacity-50"
                required
              >
                {currencies.map((item) => (
                  <option key={item.value} value={item.value}>
                    {item.label}
                  </option>
                ))}
              </select>
            </div>

            <div className="flex gap-3 rounded-xl border border-border bg-muted/30 p-4">
              <Info className="mt-0.5 size-4 shrink-0 text-muted-foreground" />

              <p className="text-xs leading-5 text-muted-foreground">
                Yeni hesap aktif durumda ve sıfır bakiye ile oluşturulur.
                Hesap numarası ve hesap kimliği banka servisi tarafından
                otomatik olarak belirlenir.
              </p>
            </div>

            {hasMatchingPendingAttempt &&
              !mutation.isPending &&
              !mutation.isError && (
                <p className="rounded-lg bg-muted px-3 py-2 text-xs leading-5 text-muted-foreground">
                  Bu seçim için daha önce başlatılmış bir hesap açma
                  denemesi korunuyor. Tekrar gönderdiğinizde aynı işlem
                  anahtarı kullanılacak.
                </p>
              )}

            {mutation.isError && (
              <div
                role="alert"
                className="space-y-2 rounded-xl border border-destructive/30 bg-destructive/5 p-4"
              >
                <p className="text-sm font-semibold text-destructive">
                  Hesap açılamadı
                </p>

                <p className="text-sm leading-5 text-muted-foreground">
                  {getErrorMessage(mutation.error)}
                </p>

                <p className="text-xs leading-5 text-muted-foreground">
                  Tekrar denediğinizde aynı banka, para birimi ve işlem
                  anahtarı korunacaktır.
                </p>
              </div>
            )}
          </div>

          <SheetFooter className="mt-0 border-t px-6 py-4 sm:flex-row sm:justify-end">
            <Button
              type="button"
              variant="outline"
              disabled={mutation.isPending}
              onClick={() => handleOpenChange(false)}
            >
              Vazgeç
            </Button>

            <Button
              type="submit"
              disabled={mutation.isPending}
            >
              {mutation.isPending ? (
                <>
                  <Loader2 className="size-4 animate-spin" />
                  Hesap açılıyor...
                </>
              ) : mutation.isError ? (
                "Tekrar dene"
              ) : (
                `${selectedBankLabel} hesabı aç`
              )}
            </Button>
          </SheetFooter>
        </form>
      </SheetContent>
    </Sheet>
  )
}
