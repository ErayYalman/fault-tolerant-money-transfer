import { useRef, useState, type FormEvent } from "react"
import {
  AlertCircle,
  CheckCircle2,
  Landmark,
  RefreshCw,
} from "lucide-react"

import {
  ApiAuthenticationError,
  ApiError,
  ApiNetworkError,
  ApiTimeoutError,
} from "@/lib/api/api-error"

import { Button } from "@/components/ui/button"
import {
  Sheet,
  SheetContent,
  SheetDescription,
  SheetFooter,
  SheetHeader,
  SheetTitle,
} from "@/components/ui/sheet"

import {
  useOpenAccount,
  type AccountBank,
  type OpenAccountVariables,
} from "@/features/accounts/hooks/useOpenAccount"

interface OpenAccountSheetProps {
  open: boolean
  onOpenChange: (open: boolean) => void
  initialBank: AccountBank
}

interface OpenedAccount {
  bank: AccountBank
  accountNumber?: string
  currency: string
}

const CURRENCIES = [
  { value: "TRY", label: "Türk lirası (TRY)" },
  { value: "USD", label: "ABD doları (USD)" },
  { value: "EUR", label: "Euro (EUR)" },
  { value: "GBP", label: "İngiliz sterlini (GBP)" },
] as const

function getBankLabel(bank: AccountBank): string {
  return bank === "BANK_A" ? "Bank A" : "Bank B"
}

function isAmbiguousOpeningError(error: unknown): boolean {
  if (
    error instanceof ApiNetworkError ||
    error instanceof ApiTimeoutError
  ) {
    return true
  }

  if (error instanceof ApiAuthenticationError) {
    return false
  }

  if (error instanceof ApiError) {
    return error.status === 408 || error.status >= 500
  }

  // Sonucun belirsiz olduğu bilinmeyen hatalarda aynı
  // idempotency anahtarını korumayı tercih ediyoruz.
  return true
}

function getOpeningErrorMessage(error: unknown): string {
  if (error instanceof ApiAuthenticationError) {
    return "Oturum doğrulanamadı. Yeniden giriş yaparak tekrar deneyin."
  }

  if (
    error instanceof ApiNetworkError ||
    error instanceof ApiTimeoutError
  ) {
    return "Sunucudan kesin yanıt alınamadı. Hesap açılışı tamamlanmış olabilir. Aynı isteği aynı idempotency anahtarıyla tekrar göndererek sonucu kontrol edin."
  }

  if (error instanceof ApiError) {
    if (error.status === 400) {
      return "Hesap açma bilgileri geçersiz. Para birimi ve istek alanlarını kontrol edin."
    }

    if (error.status === 401) {
      return "Oturumunuz doğrulanamadı. Tekrar giriş yapmanız gerekiyor."
    }

    if (error.status === 403) {
      return "Hesap açmak için CUSTOMER rolüne sahip olmanız gerekiyor."
    }

    if (error.status === 409) {
      return "Idempotency anahtarı çakışması oluştu. Yeni bir hesap açma isteği başlatmayı deneyin."
    }

    if (error.status === 422) {
      return "Hesap açma isteği iş kuralları nedeniyle kabul edilmedi."
    }

    if (error.status === 429) {
      return "Çok fazla istek gönderildi. Bir süre bekleyip tekrar deneyin."
    }

    if (error.status >= 500) {
      return "Sunucu hatası nedeniyle işlemin sonucu belirsiz. Aynı isteği aynı anahtarla tekrar göndererek sonucu kontrol edin."
    }
  }

  return "Hesap açılırken beklenmeyen bir hata oluştu. İşlemin sonucunu doğrulamak için aynı isteği tekrar deneyin."
}

export function OpenAccountSheet({
  open,
  onOpenChange,
  initialBank,
}: OpenAccountSheetProps) {
  const openAccountMutation = useOpenAccount()
  const submissionInFlight = useRef(false)

  const [bank, setBank] = useState<AccountBank>(initialBank)
  const [currency, setCurrency] = useState("TRY")

  const [pendingRequest, setPendingRequest] =
    useState<OpenAccountVariables | null>(null)

  const [submissionError, setSubmissionError] =
    useState<unknown>(null)

  const [isAmbiguousOutcome, setIsAmbiguousOutcome] =
    useState(false)

  const [openedAccount, setOpenedAccount] =
    useState<OpenedAccount | null>(null)

  const isPending = openAccountMutation.isPending

  const isFormLocked = isPending || isAmbiguousOutcome

  async function sendOpenAccountRequest(
    request: OpenAccountVariables,
  ) {
    if (submissionInFlight.current) {
      return
    }

    submissionInFlight.current = true
    setSubmissionError(null)

    try {
      const response =
        await openAccountMutation.mutateAsync(request)

      setOpenedAccount({
        bank: request.bank,
        accountNumber: response.accountNumber,
        currency: response.currency ?? request.currency,
      })

      setPendingRequest(null)
      setIsAmbiguousOutcome(false)
    } catch (error) {
      setSubmissionError(error)

      if (isAmbiguousOpeningError(error)) {
        // İlk isteğin banka, para birimi ve idempotency
        // anahtarını aynen sakla.
        setPendingRequest(request)
        setIsAmbiguousOutcome(true)
      } else {
        setPendingRequest(null)
        setIsAmbiguousOutcome(false)
      }
    } finally {
      submissionInFlight.current = false
    }
  }

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()

    if (isFormLocked || isPending) {
      return
    }

    const request: OpenAccountVariables = {
      bank,
      currency,
      idempotencyKey: crypto.randomUUID(),
    }

    void sendOpenAccountRequest(request)
  }

  function handleRetry() {
    if (!pendingRequest || isPending) {
      return
    }

    // Yeni UUID üretme. İlk isteğin aynısını tekrar gönder.
    void sendOpenAccountRequest(pendingRequest)
  }

  function resetAfterSuccess() {
    setBank(initialBank)
    setCurrency("TRY")
    setPendingRequest(null)
    setSubmissionError(null)
    setIsAmbiguousOutcome(false)
    setOpenedAccount(null)
    openAccountMutation.reset()
  }

  function handleOpenChange(nextOpen: boolean) {
    if (!nextOpen && isPending) {
      return
    }

    if (!nextOpen) {
      if (openedAccount) {
        resetAfterSuccess()
      } else if (!isAmbiguousOutcome) {
        setSubmissionError(null)
        openAccountMutation.reset()
      }

      // Belirsiz sonuç varsa pendingRequest korunur.
      // Panel tekrar açıldığında aynı istekle devam edilir.
    }

    onOpenChange(nextOpen)
  }

  function handleBankChange(nextBank: AccountBank) {
    if (isFormLocked) {
      return
    }

    setBank(nextBank)
    setSubmissionError(null)
  }

  function handleCurrencyChange(nextCurrency: string) {
    if (isFormLocked) {
      return
    }

    setCurrency(nextCurrency)
    setSubmissionError(null)
  }

  return (
    <Sheet
      open={open}
      onOpenChange={handleOpenChange}
    >
      <SheetContent
        side="right"
        className="w-full overflow-y-auto sm:max-w-md"
        showCloseButton={!isPending}
      >
        <SheetHeader className="border-b border-border/70 pr-12">
          <SheetTitle>Yeni hesap aç</SheetTitle>

          <SheetDescription>
            Açmak istediğiniz bankayı ve hesap para birimini seçin.
            Banka hesaplarınızı istediğiniz zaman oluşturabilirsiniz.
          </SheetDescription>
        </SheetHeader>

        {openedAccount ? (
          <div className="flex flex-1 flex-col justify-center gap-5 px-4 pb-4">
            <div
              role="status"
              className="rounded-xl border border-primary/20 bg-primary/5 p-5"
            >
              <div className="flex size-11 items-center justify-center rounded-full bg-primary/10 text-primary">
                <CheckCircle2 className="size-6" />
              </div>

              <h3 className="mt-4 text-base font-semibold">
                Hesabınız başarıyla açıldı
              </h3>

              <p className="mt-2 text-sm leading-6 text-muted-foreground">
                {getBankLabel(openedAccount.bank)} bünyesinde
                {` ${openedAccount.currency} `}
                para birimli hesabınız oluşturuldu.
              </p>

              {openedAccount.accountNumber && (
                <div className="mt-4 border-t border-border/70 pt-4">
                  <p className="text-xs text-muted-foreground">
                    Hesap numarası
                  </p>

                  <p className="mt-1 break-all font-mono text-sm font-medium">
                    {openedAccount.accountNumber}
                  </p>
                </div>
              )}
            </div>

            <div className="rounded-lg bg-muted/50 p-4 text-sm leading-6 text-muted-foreground">
              Yeni hesabınız aktif ve başlangıç bakiyesi sıfırdır.
              Hesaplarım ekranında güncel hesap listenizi
              görüntüleyebilirsiniz.
            </div>

            <SheetFooter className="px-0">
              <Button
                type="button"
                className="w-full"
                onClick={() => handleOpenChange(false)}
              >
                Tamam
              </Button>
            </SheetFooter>
          </div>
        ) : (
          <form
            onSubmit={handleSubmit}
            className="flex min-h-0 flex-1 flex-col"
          >
            <div className="flex-1 space-y-6 overflow-y-auto px-4 pb-4">
              <div className="space-y-3">
                <p className="text-sm font-medium">
                  Banka seçimi
                </p>

                <div className="grid grid-cols-2 gap-3">
                  {(["BANK_A", "BANK_B"] as const).map(
                    (bankOption) => {
                      const selected = bank === bankOption

                      return (
                        <button
                          key={bankOption}
                          type="button"
                          aria-pressed={selected}
                          disabled={isFormLocked}
                          onClick={() => handleBankChange(bankOption)}
                          className={`flex min-h-24 flex-col items-start justify-between rounded-xl border p-4 text-left transition-colors disabled:cursor-not-allowed disabled:opacity-50 ${
                            selected
                              ? "border-primary bg-primary/5 ring-1 ring-primary/30"
                              : "border-border bg-background hover:bg-muted/50"
                          }`}
                        >
                          <Landmark
                            className={`size-5 ${
                              selected
                                ? "text-primary"
                                : "text-muted-foreground"
                            }`}
                          />

                          <span className="text-sm font-semibold">
                            {getBankLabel(bankOption)}
                          </span>

                          <span className="text-xs text-muted-foreground">
                            {selected ? "Seçildi" : "Hesap aç"}
                          </span>
                        </button>
                      )
                    },
                  )}
                </div>
              </div>

              <div className="space-y-2">
                <label
                  htmlFor="open-account-currency"
                  className="text-sm font-medium"
                >
                  Hesap para birimi
                </label>

                <select
                  id="open-account-currency"
                  value={currency}
                  onChange={(event) =>
                    handleCurrencyChange(event.target.value)
                  }
                  disabled={isFormLocked}
                  className="h-10 w-full rounded-lg border border-input bg-transparent px-3 text-sm outline-none transition-colors focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50 disabled:cursor-not-allowed disabled:opacity-50"
                >
                  {CURRENCIES.map((option) => (
                    <option
                      key={option.value}
                      value={option.value}
                    >
                      {option.label}
                    </option>
                  ))}
                </select>

                <p className="text-xs leading-5 text-muted-foreground">
                  Hesabınız yalnızca seçtiğiniz para birimiyle
                  işlem yapacak şekilde oluşturulur.
                </p>
              </div>

              <div className="rounded-lg bg-muted/50 p-4">
                <p className="text-sm font-medium">
                  Hesap açılışı hakkında
                </p>

                <p className="mt-2 text-sm leading-6 text-muted-foreground">
                  Hesabınız aktif durumda ve sıfır bakiye ile
                  oluşturulacaktır. Bu işlem mevcut hesaplarınızdan
                  para aktarmaz veya yeni bakiye üretmez.
                </p>
              </div>

              {submissionError !== null && (
                <div
                  role="alert"
                  className="rounded-lg border border-destructive/30 bg-destructive/5 p-3 text-sm text-destructive"
                >
                  {getOpeningErrorMessage(submissionError)}
                </div>
              )}

              {isAmbiguousOutcome && pendingRequest && (
                <div className="space-y-3 rounded-lg border border-amber-500/30 bg-amber-500/5 p-4">
                  <div className="flex items-start gap-2">
                    <AlertCircle className="mt-0.5 size-4 shrink-0 text-amber-600" />

                    <div>
                      <p className="text-sm font-semibold">
                        Hesap açılışının sonucu doğrulanamadı
                      </p>

                      <p className="mt-1 text-sm leading-6 text-muted-foreground">
                        İlk istek sunucuda tamamlanmış olabilir.
                        Yeni bir istek oluşturmak yerine aynı işlemi
                        aynı anahtarla tekrar göndererek sonucu
                        doğrulayın.
                      </p>
                    </div>
                  </div>

                  <Button
                    type="button"
                    variant="outline"
                    className="w-full"
                    onClick={handleRetry}
                    disabled={isPending}
                  >
                    {isPending ? (
                      <>
                        <RefreshCw className="size-4 animate-spin" />
                        Sonuç kontrol ediliyor...
                      </>
                    ) : (
                      "Aynı İsteği Tekrar Gönder"
                    )}
                  </Button>
                </div>
              )}
            </div>

            {!isAmbiguousOutcome && (
              <SheetFooter className="border-t border-border/70">
                <Button
                  type="submit"
                  className="w-full"
                  disabled={isPending}
                >
                  {isPending ? (
                    <>
                      <RefreshCw className="size-4 animate-spin" />
                      Hesap oluşturuluyor...
                    </>
                  ) : (
                    "Hesap Aç"
                  )}
                </Button>

                <p className="text-center text-xs text-muted-foreground">
                  Hesap açılışı mevcut hesaplarınızı etkilemez.
                </p>
              </SheetFooter>
            )}
          </form>
        )}
      </SheetContent>
    </Sheet>
  )
}
