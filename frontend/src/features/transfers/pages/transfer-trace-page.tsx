import { useState, type FormEvent } from "react"
import {
  Activity,
  AlertCircle,
  ArrowLeftRight,
  CheckCircle2,
  CircleDot,
  Clock3,
  Database,
  RefreshCw,
  Search,
  Workflow,
  XCircle,
} from "lucide-react"

import {
  ApiAuthenticationError,
  ApiError,
  ApiNetworkError,
  ApiTimeoutError,
} from "@/lib/api/api-error"

import {
  type TransferTraceResponse,
  type TraceTransferStatus,
} from "@/features/transfers/api/transfer-trace.api"

import { useTransferTrace } from "@/features/transfers/hooks/useTransferTrace"

import { SagaFlowDiagram } from "@/features/transfers/components/saga-flow-diagram"

import { Button } from "@/components/ui/button"
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card"
import { Input } from "@/components/ui/input"
import { Skeleton } from "@/components/ui/skeleton"

const UUID_PATTERN =
  /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i

const STATUS_PRESENTATIONS: Record<
  TraceTransferStatus,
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

const SAGA_STEP_LABELS: Record<string, string> = {
  DEBIT: "Borçlandırma",
  CREDIT: "Alacaklandırma",
  COMPENSATION: "Telafi",
  FINISHED: "Tamamlandı",
}

function formatDateTime(value: string | null | undefined): string {
  if (!value) {
    return "—"
  }

  const date = new Date(value)

  if (Number.isNaN(date.getTime())) {
    return "—"
  }

  return new Intl.DateTimeFormat("tr-TR", {
    dateStyle: "medium",
    timeStyle: "medium",
    timeZone: "Europe/Istanbul",
  }).format(date)
}

function formatMoney(amount: number, currency: string): string {
  try {
    return new Intl.NumberFormat("tr-TR", {
      style: "currency",
      currency,
    }).format(amount)
  } catch {
    return `${new Intl.NumberFormat("tr-TR", {
      minimumFractionDigits: 2,
      maximumFractionDigits: 4,
    }).format(amount)} ${currency}`
  }
}

function getBankLabel(bank: string): string {
  return bank === "BANK_A" ? "Bank A" : "Bank B"
}

function getErrorMessage(error: unknown): string {
  if (error instanceof ApiAuthenticationError) {
    return "Oturum doğrulanamadı. Yeniden giriş yaparak tekrar deneyin."
  }

  if (error instanceof ApiNetworkError) {
    return "API Gateway servisine ulaşılamadı. Servislerin çalıştığını kontrol edin."
  }

  if (error instanceof ApiTimeoutError) {
    return "Transfer izleme isteği zamanında yanıt vermedi."
  }

  if (error instanceof ApiError) {
    if (error.status === 400) {
      return "Transfer kimliği geçersiz."
    }

    if (error.status === 401) {
      return "Oturumunuz doğrulanamadı. Tekrar giriş yapmanız gerekiyor."
    }

    if (error.status === 403) {
      return "Transfer izleme için OPERATIONS veya ADMIN rolü gerekiyor."
    }

    if (error.status === 404) {
      return "Bu ID ile eşleşen bir transfer bulunamadı."
    }

    if (error.status >= 500) {
      return "Transfer servisi şu anda yanıt veremiyor."
    }
  }

  return "Transfer izleme verileri alınırken beklenmeyen bir hata oluştu."
}

function StatusBadge({ status }: { status: TraceTransferStatus }) {
  const presentation = STATUS_PRESENTATIONS[status]

  return (
    <span
      className={`inline-flex w-fit items-center rounded-full px-3 py-1.5 text-xs font-semibold ${presentation.className}`}
    >
      {presentation.label}
    </span>
  )
}

function TraceLoadingState() {
  return (
    <div className="space-y-4">
      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        {Array.from({ length: 4 }, (_, index) => (
          <Skeleton key={index} className="h-28" />
        ))}
      </div>

      <Skeleton className="h-64" />
      <Skeleton className="h-56" />
    </div>
  )
}

function TransferSummary({
  trace,
}: {
  trace: TransferTraceResponse
}) {
  const transfer = trace.transfer

  return (
    <div className="space-y-4">
      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <Card className="border-border/70 shadow-sm">
          <CardContent className="space-y-2">
            <p className="text-xs text-muted-foreground">
              Transfer tutarı
            </p>

            <p className="text-2xl font-semibold tabular-nums">
              {formatMoney(transfer.amount, transfer.currency)}
            </p>

            <p className="text-xs text-muted-foreground">
              {getBankLabel(transfer.sourceBank)} → {getBankLabel(transfer.destinationBank)}
            </p>
          </CardContent>
        </Card>

        <Card className="border-border/70 shadow-sm">
          <CardContent className="space-y-2">
            <p className="text-xs text-muted-foreground">
              Transfer durumu
            </p>

            <div className="pt-1">
              <StatusBadge status={transfer.status} />
            </div>

            <p className="text-xs text-muted-foreground">
              Son güncelleme: {formatDateTime(transfer.updatedAt)}
            </p>
          </CardContent>
        </Card>

        <Card className="border-border/70 shadow-sm">
          <CardContent className="space-y-2">
            <p className="text-xs text-muted-foreground">
              Mevcut Saga adımı
            </p>

            <p className="text-xl font-semibold">
              {trace.saga
                ? SAGA_STEP_LABELS[trace.saga.currentStep] ?? trace.saga.currentStep
                : "Saga kaydı bulunamadı"}
            </p>

            <p className="text-xs text-muted-foreground">
              {trace.saga
                ? formatDateTime(trace.saga.updatedAt)
                : "Saga durumu mevcut değil"}
            </p>
          </CardContent>
        </Card>

        <Card className="border-border/70 shadow-sm">
          <CardContent className="space-y-2">
            <p className="text-xs text-muted-foreground">
              Outbox event sayısı
            </p>

            <p className="text-2xl font-semibold tabular-nums">
              {trace.outboxEvents.length}
            </p>

            <p className="text-xs text-muted-foreground">
              Transfer Service kayıtları
            </p>
          </CardContent>
        </Card>
      </div>

      <Card className="border-border/70 shadow-sm">
        <CardHeader className="border-b border-border/70 bg-muted/20">
          <CardTitle className="flex items-center gap-2 text-base">
            <ArrowLeftRight className="size-5 text-primary" />
            Transfer Bilgileri
          </CardTitle>

          <CardDescription>
            İşlem kimlikleri ve transferin temel bilgileri.
          </CardDescription>
        </CardHeader>

        <CardContent className="grid gap-4 sm:grid-cols-2">
          <div className="min-w-0">
            <p className="text-xs text-muted-foreground">
              Transfer ID
            </p>

            <p className="mt-1 break-all font-mono text-sm">
              {transfer.transferId}
            </p>
          </div>

          <div className="min-w-0">
            <p className="text-xs text-muted-foreground">
              Correlation ID
            </p>

            <p className="mt-1 break-all font-mono text-sm">
              {transfer.correlationId}
            </p>
          </div>

          <div>
            <p className="text-xs text-muted-foreground">
              Oluşturulma zamanı
            </p>

            <p className="mt-1 text-sm font-medium">
              {formatDateTime(transfer.createdAt)}
            </p>
          </div>

          <div>
            <p className="text-xs text-muted-foreground">
              Son güncelleme
            </p>

            <p className="mt-1 text-sm font-medium">
              {formatDateTime(transfer.updatedAt)}
            </p>
          </div>
        </CardContent>
      </Card>

      {transfer.failureReason && (
        <div
          role="status"
          className="rounded-xl border border-destructive/30 bg-destructive/5 p-4"
        >
          <div className="flex items-start gap-3">
            <AlertCircle className="mt-0.5 size-5 shrink-0 text-destructive" />

            <div>
              <p className="text-sm font-semibold text-destructive">
                Transfer hata açıklaması
              </p>

              <p className="mt-1 text-sm leading-6 text-muted-foreground">
                {transfer.failureReason}
              </p>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}

function LifecycleTimeline({
  events,
}: {
  events: TransferTraceResponse["lifecycleEvents"]
}) {
  return (
    <Card className="border-border/70 shadow-sm">
      <CardHeader className="border-b border-border/70 bg-muted/20">
        <CardTitle className="flex items-center gap-2 text-base">
          <Activity className="size-5 text-primary" />
          Transfer Yaşam Döngüsü
        </CardTitle>

        <CardDescription>
          Transfer kaydında saklanan gerçek lifecycle zaman damgaları.
        </CardDescription>
      </CardHeader>

      {events.length === 0 ? (
        <CardContent>
          <p className="py-6 text-center text-sm text-muted-foreground">
            Gösterilebilecek lifecycle olayı bulunmuyor.
          </p>
        </CardContent>
      ) : (
        <CardContent>
          <ol className="space-y-0">
            {events.map((event, index) => {
              const isLast = index === events.length - 1

              return (
                <li
                  key={`${event.eventCode}-${event.occurredAt}`}
                  className="relative flex gap-4 pb-6 last:pb-0"
                >
                  {!isLast && (
                    <span
                      aria-hidden="true"
                      className="absolute left-[11px] top-6 h-[calc(100%-18px)] w-px bg-border"
                    />
                  )}

                  <div className="relative z-10 flex size-6 shrink-0 items-center justify-center rounded-full bg-primary/10 text-primary">
                    {index === events.length - 1 ? (
                      <CheckCircle2 className="size-4" />
                    ) : (
                      <CircleDot className="size-4" />
                    )}
                  </div>

                  <div className="min-w-0 flex-1">
                    <div className="flex flex-col justify-between gap-1 sm:flex-row sm:items-center">
                      <p className="text-sm font-semibold">
                        {event.title}
                      </p>

                      <time className="text-xs text-muted-foreground">
                        {formatDateTime(event.occurredAt)}
                      </time>
                    </div>

                    {event.description && (
                      <p className="mt-1 text-sm leading-5 text-muted-foreground">
                        {event.description}
                      </p>
                    )}

                    <p className="mt-1 font-mono text-[10px] text-muted-foreground">
                      {event.eventCode}
                    </p>
                  </div>
                </li>
              )
            })}
          </ol>
        </CardContent>
      )}
    </Card>
  )
}

function OutboxEvents({
  events,
}: {
  events: TransferTraceResponse["outboxEvents"]
}) {
  return (
    <Card className="border-border/70 shadow-sm">
      <CardHeader className="border-b border-border/70 bg-muted/20">
        <CardTitle className="flex items-center gap-2 text-base">
          <Database className="size-5 text-primary" />
          Transfer Service Outbox
        </CardTitle>

        <CardDescription>
          Bu transfere ait Outbox event metadata kayıtları.
          Event payload içerikleri gösterilmez.
        </CardDescription>
      </CardHeader>

      {events.length === 0 ? (
        <CardContent>
          <p className="py-6 text-center text-sm text-muted-foreground">
            Bu transfer için Outbox kaydı bulunamadı.
          </p>
        </CardContent>
      ) : (
        <CardContent className="space-y-3">
          {events.map((event) => {
            const published = event.status === "PUBLISHED"

            return (
              <div
                key={event.eventId}
                className="grid gap-3 rounded-lg border border-border/70 p-3 sm:grid-cols-[1fr_auto] sm:items-center"
              >
                <div className="min-w-0">
                  <p className="break-all font-mono text-sm font-medium">
                    {event.eventType}
                  </p>

                  <p className="mt-1 break-all font-mono text-[10px] text-muted-foreground">
                    {event.eventId}
                  </p>

                  <p className="mt-2 text-xs text-muted-foreground">
                    Oluşturuldu: {formatDateTime(event.createdAt)}
                  </p>

                  <p className="mt-1 text-xs text-muted-foreground">
                    Yayınlandı: {formatDateTime(event.publishedAt)}
                  </p>
                </div>

                <span
                  className={`inline-flex w-fit items-center gap-1.5 rounded-full px-2.5 py-1 text-xs font-medium ${
                    published
                      ? "bg-primary/10 text-primary"
                      : "bg-amber-100 text-amber-800"
                  }`}
                >
                  {published ? (
                    <CheckCircle2 className="size-3.5" />
                  ) : (
                    <Clock3 className="size-3.5" />
                  )}

                  {published ? "Yayınlandı" : "Bekliyor"}
                </span>
              </div>
            )
          })}
        </CardContent>
      )}
    </Card>
  )
}

export function TransferTracePage() {
  const [transferIdInput, setTransferIdInput] = useState("")
  const [selectedTransferId, setSelectedTransferId] = useState<string>()
  const [validationError, setValidationError] = useState<string>()

  const traceQuery = useTransferTrace(selectedTransferId)

  function submitSearch(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()

    const transferId = transferIdInput.trim()

    if (!UUID_PATTERN.test(transferId)) {
      setValidationError("Geçerli bir Transfer UUID girin.")
      return
    }

    setValidationError(undefined)
    setSelectedTransferId(transferId)
  }

  return (
    <div className="space-y-8">
      <section className="flex flex-col justify-between gap-4 sm:flex-row sm:items-end">
        <div className="space-y-2">
          <p className="text-xs font-semibold tracking-[0.16em] text-primary">
            OPERASYON
          </p>

          <h1 className="text-2xl font-semibold tracking-tight sm:text-3xl">
            Transfer İzleme
          </h1>

          <p className="max-w-3xl text-sm leading-6 text-muted-foreground">
            Transfer UUID üzerinden dağıtık işlem yaşam döngüsünü,
            mevcut Saga adımını ve Outbox event kayıtlarını inceleyin.
          </p>
        </div>

        {selectedTransferId && (
          <Button
            variant="outline"
            size="sm"
            onClick={() => void traceQuery.refetch()}
            disabled={traceQuery.isFetching}
          >
            <RefreshCw
              className={`size-4 ${traceQuery.isFetching ? "animate-spin" : ""}`}
            />
            Yenile
          </Button>
        )}
      </section>

      <Card className="border-border/70 shadow-sm">
        <CardHeader className="border-b border-border/70 bg-muted/20">
          <CardTitle className="flex items-center gap-2 text-base">
            <Search className="size-5 text-primary" />
            Transfer ara
          </CardTitle>

          <CardDescription>
            Transfer oluşturma yanıtında dönen Transfer ID değerini girin.
          </CardDescription>
        </CardHeader>

        <CardContent>
          <form
            className="grid gap-3 sm:grid-cols-[1fr_auto]"
            onSubmit={submitSearch}
          >
            <div className="space-y-2">
              <label
                htmlFor="transfer-trace-id"
                className="text-sm font-medium"
              >
                Transfer ID
              </label>

              <Input
                id="transfer-trace-id"
                value={transferIdInput}
                onChange={(event) => {
                  setTransferIdInput(event.target.value)
                  setValidationError(undefined)
                }}
                placeholder="xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx"
                className="h-11 font-mono"
                aria-invalid={Boolean(validationError)}
                autoComplete="off"
              />

              {validationError && (
                <p role="alert" className="text-xs text-destructive">
                  {validationError}
                </p>
              )}
            </div>

            <div className="flex items-end">
              <Button
                type="submit"
                className="h-11 w-full sm:w-auto"
                disabled={traceQuery.isFetching}
              >
                <Search className="size-4" />
                Transferi Bul
              </Button>
            </div>
          </form>
        </CardContent>
      </Card>

      {!selectedTransferId ? (
        <Card className="border-dashed shadow-none">
          <CardContent className="flex min-h-56 flex-col items-center justify-center px-6 py-10 text-center">
            <div className="mb-4 flex size-12 items-center justify-center rounded-xl bg-primary/10 text-primary">
              <Workflow className="size-6" />
            </div>

            <h2 className="text-base font-semibold">
              Transfer izlemeye hazır
            </h2>

            <p className="mt-2 max-w-lg text-sm leading-6 text-muted-foreground">
              Bir Transfer ID girerek Saga adımlarını, lifecycle
              zaman çizelgesini ve Outbox event kayıtlarını görüntüleyin.
            </p>
          </CardContent>
        </Card>
      ) : traceQuery.isPending ? (
        <TraceLoadingState />
      ) : traceQuery.isError && !traceQuery.data ? (
        <Card className="border-destructive/30 shadow-none">
          <CardContent className="flex min-h-56 flex-col items-center justify-center px-6 py-10 text-center">
            <div className="mb-4 flex size-12 items-center justify-center rounded-xl bg-destructive/10 text-destructive">
              <XCircle className="size-6" />
            </div>

            <h2 className="text-base font-semibold">
              Transfer izleme verisi alınamadı
            </h2>

            <p className="mt-2 max-w-lg text-sm leading-6 text-muted-foreground">
              {getErrorMessage(traceQuery.error)}
            </p>

            <Button
              className="mt-5"
              variant="outline"
              onClick={() => void traceQuery.refetch()}
              disabled={traceQuery.isFetching}
            >
              <RefreshCw className="size-4" />
              Tekrar Dene
            </Button>
          </CardContent>
        </Card>
      ) : traceQuery.data ? (
        <div className="space-y-4">
          {traceQuery.isRefetchError && (
            <div
              role="status"
              className="rounded-lg border border-amber-500/30 bg-amber-500/5 p-3 text-sm text-muted-foreground"
            >
              Güncel transfer bilgisi alınamadı. Son başarılı sorgudaki
              veriler gösterilmeye devam ediyor.
            </div>
          )}

          <TransferSummary trace={traceQuery.data} />

          <SagaFlowDiagram trace={traceQuery.data} />

          <div className="grid gap-4 xl:grid-cols-2">
            <LifecycleTimeline
              events={traceQuery.data.lifecycleEvents}
            />

            <OutboxEvents
              events={traceQuery.data.outboxEvents}
            />
          </div>

          <p className="text-xs leading-5 text-muted-foreground">
            Otomatik yenileme yalnızca transfer terminal duruma ulaşana
            kadar devam eder. Zaman çizelgesi, backend'de kalıcı olarak
            saklanan lifecycle zaman damgalarını gösterir; ayrı bir
            Saga event geçmişi olarak yorumlanmamalıdır.
          </p>
        </div>
      ) : null}
    </div>
  )
}
