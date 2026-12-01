import {
  ArrowRight,
  CheckCircle2,
  CircleDot,
  Clock3,
  GitBranch,
  MinusCircle,
  Workflow,
  XCircle,
  type LucideIcon,
} from "lucide-react"

import {
  type TransferTraceResponse,
} from "@/features/transfers/api/transfer-trace.api"

import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card"

type FlowStepState =
  | "COMPLETED"
  | "ACTIVE"
  | "FAILED"
  | "PENDING"
  | "SKIPPED"

interface FlowStep {
  title: string
  description: string
  state: FlowStepState
  occurredAt?: string | null
  timestampLabel?: string
}

const STEP_PRESENTATIONS: Record<
  FlowStepState,
  {
    label: string
    className: string
    icon: LucideIcon
  }
> = {
  COMPLETED: {
    label: "Tamamlandı",
    className: "border-primary/30 bg-primary/10 text-primary",
    icon: CheckCircle2,
  },
  ACTIVE: {
    label: "Devam ediyor",
    className: "border-amber-500/30 bg-amber-500/10 text-amber-800",
    icon: Clock3,
  },
  FAILED: {
    label: "Başarısız",
    className: "border-destructive/30 bg-destructive/10 text-destructive",
    icon: XCircle,
  },
  PENDING: {
    label: "Bekliyor",
    className: "border-border bg-muted text-muted-foreground",
    icon: CircleDot,
  },
  SKIPPED: {
    label: "Gerekmedi",
    className: "border-border border-dashed bg-muted/40 text-muted-foreground",
    icon: MinusCircle,
  },
}

const SAGA_STEP_LABELS: Record<string, string> = {
  DEBIT: "Borçlandırma",
  CREDIT: "Alacaklandırma",
  COMPENSATION: "Telafi",
  FINISHED: "Sonlandı",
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

function findEvent(
  trace: TransferTraceResponse,
  eventCode: string,
): TransferTraceResponse["lifecycleEvents"][number] | undefined {
  return trace.lifecycleEvents.find(
    (event) => event.eventCode === eventCode,
  )
}

function StageStatus({
  state,
}: {
  state: FlowStepState
}) {
  const presentation = STEP_PRESENTATIONS[state]
  const Icon = presentation.icon

  return (
    <span
      className={`inline-flex w-fit items-center gap-1.5 rounded-full border px-2.5 py-1 text-xs font-medium ${presentation.className}`}
    >
      <Icon className="size-3.5" />
      {presentation.label}
    </span>
  )
}

function SagaStageCard({
  number,
  step,
}: {
  number: string
  step: FlowStep
}) {
  return (
    <div className="flex min-w-0 flex-col gap-3 rounded-xl border border-border/70 bg-card p-4 shadow-none">
      <div className="flex items-center justify-between gap-2">
        <span className="flex size-7 items-center justify-center rounded-lg bg-muted text-xs font-semibold text-muted-foreground">
          {number}
        </span>

        <StageStatus state={step.state} />
      </div>

      <div className="min-w-0">
        <h3 className="text-sm font-semibold">
          {step.title}
        </h3>

        <p className="mt-1 text-xs leading-5 text-muted-foreground">
          {step.description}
        </p>
      </div>

      {step.occurredAt && (
        <div className="border-t border-border/70 pt-2">
          <p className="text-[10px] font-medium uppercase tracking-wide text-muted-foreground">
            {step.timestampLabel ?? "Gerçekleşme zamanı"}
          </p>

          <time className="mt-1 block text-xs font-medium">
            {formatDateTime(step.occurredAt)}
          </time>
        </div>
      )}
    </div>
  )
}

function getDebitStep(trace: TransferTraceResponse): FlowStep {
  const status = trace.transfer.status

  const requested = findEvent(trace, "DEBIT_REQUESTED")
  const completed = findEvent(trace, "DEBIT_COMPLETED")
  const failed = findEvent(trace, "DEBIT_FAILED")

  if (status === "DEBIT_FAILED" || failed) {
    return {
      title: "Bank A borçlandırma",
      description:
        trace.transfer.failureReason ??
        "Kaynak bankadaki borçlandırma işlemi başarısız oldu.",
      state: "FAILED",
      occurredAt: failed?.occurredAt,
    }
  }

  if (completed) {
    return {
      title: "Bank A borçlandırma",
      description:
        "Kaynak banka işlemi başarıyla tamamlandı.",
      state: "COMPLETED",
      occurredAt: completed.occurredAt,
    }
  }

  if (requested) {
    return {
      title: "Bank A borçlandırma",
      description:
        "Borçlandırma talebi oluşturuldu; sonuç henüz lifecycle kaydına yansımadı.",
      state: "ACTIVE",
      occurredAt: requested.occurredAt,
      timestampLabel: "Talep zamanı",
    }
  }

  return {
    title: "Bank A borçlandırma",
    description: "Borçlandırma adımı henüz başlatılmadı.",
    state: "PENDING",
  }
}

function getCreditStep(trace: TransferTraceResponse): FlowStep {
  const status = trace.transfer.status

  const requested = findEvent(trace, "CREDIT_REQUESTED")
  const completed =
    findEvent(trace, "TRANSFER_COMPLETED") ??
    findEvent(trace, "CREDIT_COMPLETED")

  const creditFailed =
    status === "CREDIT_FAILED" ||
    status === "COMPENSATING" ||
    status === "COMPENSATED"

  if (creditFailed) {
    return {
      title: "Bank B alacaklandırma",
      description:
        trace.transfer.failureReason ??
        "Hedef bankadaki işlem başarısız oldu. Telafi akışı devreye girdi.",
      state: "FAILED",
    }
  }

  if (completed) {
    return {
      title: "Bank B alacaklandırma",
      description:
        "Hedef banka işlemi başarıyla tamamlandı.",
      state: "COMPLETED",
      occurredAt: completed.occurredAt,
    }
  }

  if (requested) {
    return {
      title: "Bank B alacaklandırma",
      description:
        "Alacaklandırma talebi oluşturuldu; sonuç henüz lifecycle kaydına yansımadı.",
      state: "ACTIVE",
      occurredAt: requested.occurredAt,
      timestampLabel: "Talep zamanı",
    }
  }

  if (status === "DEBIT_FAILED") {
    return {
      title: "Bank B alacaklandırma",
      description:
        "Kaynak bankadaki borçlandırma başarısız olduğu için bu adıma geçilmedi.",
      state: "SKIPPED",
    }
  }

  return {
    title: "Bank B alacaklandırma",
    description: "Alacaklandırma adımı henüz başlatılmadı.",
    state: "PENDING",
  }
}

function getTransferResultStep(
  trace: TransferTraceResponse,
): FlowStep {
  const status = trace.transfer.status

  if (status === "COMPLETED") {
    const completed =
      findEvent(trace, "TRANSFER_COMPLETED") ??
      findEvent(trace, "CREDIT_COMPLETED")

    return {
      title: "Transfer tamamlandı",
      description:
        "Debit ve credit adımları başarıyla tamamlandı.",
      state: "COMPLETED",
      occurredAt: completed?.occurredAt,
    }
  }

  if (status === "DEBIT_FAILED") {
    const failed = findEvent(trace, "DEBIT_FAILED")

    return {
      title: "Transfer başarısız",
      description:
        "Kaynak banka borçlandırma işlemi başarısız olduğu için transfer sonlandı.",
      state: "FAILED",
      occurredAt: failed?.occurredAt,
    }
  }

  if (status === "CREDIT_FAILED") {
    return {
      title: "Telafi bekleniyor",
      description:
        "Alacaklandırma başarısız. Transfer henüz telafi aşamasına geçmedi.",
      state: "ACTIVE",
    }
  }

  if (status === "COMPENSATING") {
    const requested = findEvent(trace, "COMPENSATION_REQUESTED")

    return {
      title: "Telafi devam ediyor",
      description:
        "Kaynak bankadaki borçlandırmanın geri alınması bekleniyor.",
      state: "ACTIVE",
      occurredAt: requested?.occurredAt,
      timestampLabel: "Telafi başlangıcı",
    }
  }

  if (status === "COMPENSATED") {
    const completed = findEvent(trace, "COMPENSATION_COMPLETED")

    return {
      title: "Telafi tamamlandı",
      description:
        "Kaynak bankadaki borçlandırma geri alındı. Transfer tamamlanmadı; telafi başarıyla sonuçlandı.",
      state: "COMPLETED",
      occurredAt: completed?.occurredAt,
    }
  }

  return {
    title: "Transfer devam ediyor",
    description:
      "Transfer henüz terminal bir duruma ulaşmadı.",
    state: "PENDING",
  }
}

function getCompensationStep(
  trace: TransferTraceResponse,
): FlowStep {
  const status = trace.transfer.status

  if (status === "COMPENSATED") {
    const completed = findEvent(trace, "COMPENSATION_COMPLETED")

    return {
      title: "Debit telafisi",
      description:
        "Bank A üzerindeki borçlandırma geri alındı.",
      state: "COMPLETED",
      occurredAt: completed?.occurredAt,
    }
  }

  if (status === "COMPENSATING") {
    const requested = findEvent(trace, "COMPENSATION_REQUESTED")

    return {
      title: "Debit telafisi",
      description:
        "Telafi komutu oluşturuldu. Kaynak bankadan sonuç bekleniyor.",
      state: "ACTIVE",
      occurredAt: requested?.occurredAt,
      timestampLabel: "Telafi başlangıcı",
    }
  }

  if (status === "CREDIT_FAILED") {
    return {
      title: "Debit telafisi",
      description:
        "Alacaklandırma başarısız. Telafi adımının başlaması bekleniyor.",
      state: "PENDING",
    }
  }

  return {
    title: "Debit telafisi",
    description:
      "Bu transfer akışında telafi adımına ihtiyaç duyulmadı.",
    state: "SKIPPED",
  }
}

export function SagaFlowDiagram({
  trace,
}: {
  trace: TransferTraceResponse
}) {
  const started = findEvent(trace, "TRANSFER_STARTED")

  const startStep: FlowStep = {
    title: "Transfer oluşturuldu",
    description:
      "Transfer ve Saga kayıtları oluşturuldu.",
    state: started ? "COMPLETED" : "PENDING",
    occurredAt: started?.occurredAt,
  }

  const debitStep = getDebitStep(trace)
  const creditStep = getCreditStep(trace)
  const resultStep = getTransferResultStep(trace)
  const compensationStep = getCompensationStep(trace)

  const currentSagaStep = trace.saga
    ? SAGA_STEP_LABELS[trace.saga.currentStep] ??
      trace.saga.currentStep
    : "Saga kaydı bulunamadı"

  return (
    <Card className="border-border/70 shadow-sm">
      <CardHeader className="border-b border-border/70 bg-muted/20">
        <div className="flex flex-col justify-between gap-3 sm:flex-row sm:items-center">
          <div>
            <CardTitle className="flex items-center gap-2 text-base">
              <Workflow className="size-5 text-primary" />
              Görsel Saga Akışı
            </CardTitle>

            <CardDescription className="mt-1">
              Normal transfer ve telafi dallarının gerçek işlem durumları.
            </CardDescription>
          </div>

          <div className="rounded-lg border border-border/70 bg-background px-3 py-2">
            <p className="text-[10px] font-medium uppercase tracking-wide text-muted-foreground">
              Mevcut Saga adımı
            </p>

            <p className="mt-1 text-sm font-semibold">
              {currentSagaStep}
            </p>

            {trace.saga && (
              <p className="mt-1 text-[10px] text-muted-foreground">
                Güncellendi: {formatDateTime(trace.saga.updatedAt)}
              </p>
            )}
          </div>
        </div>
      </CardHeader>

      <CardContent className="space-y-5 pt-5">
        <div>
          <p className="mb-3 text-xs font-semibold tracking-wide text-muted-foreground">
            ANA TRANSFER AKIŞI
          </p>

          <div className="grid gap-3 md:grid-cols-2 xl:grid-cols-[minmax(0,1fr)_auto_minmax(0,1fr)_auto_minmax(0,1fr)_auto_minmax(0,1fr)_auto_minmax(0,1fr)] xl:items-center">
            <SagaStageCard number="01" step={startStep} />

            <ArrowRight className="mx-auto hidden size-5 text-muted-foreground xl:block" />

            <SagaStageCard number="02" step={debitStep} />

            <ArrowRight className="mx-auto hidden size-5 text-muted-foreground xl:block" />

            <SagaStageCard number="03" step={creditStep} />

            <ArrowRight className="mx-auto hidden size-5 text-muted-foreground xl:block" />

            <SagaStageCard number="04" step={resultStep} />
          </div>
        </div>

        <div className="rounded-xl border border-dashed border-amber-500/40 bg-amber-500/[0.03] p-4">
          <div className="mb-3 flex items-center gap-2">
            <GitBranch className="size-4 text-amber-700" />

            <div>
              <p className="text-sm font-semibold">
                Alternatif telafi dalı
              </p>

              <p className="text-xs text-muted-foreground">
                Bank B alacaklandırması başarısız olduğunda çalışır.
              </p>
            </div>
          </div>

          <div className="grid gap-3 md:grid-cols-[auto_minmax(0,1fr)] md:items-center">
            <div className="flex items-center gap-2 text-xs text-muted-foreground">
              <XCircle className="size-4 shrink-0 text-destructive" />
              Credit başarısız
              <ArrowRight className="size-4 shrink-0" />
            </div>

            <SagaStageCard
              number="05"
              step={compensationStep}
            />
          </div>
        </div>

        <div className="flex flex-wrap gap-2">
          {(
            [
              "COMPLETED",
              "ACTIVE",
              "FAILED",
              "PENDING",
              "SKIPPED",
            ] as const
          ).map((state) => (
            <StageStatus key={state} state={state} />
          ))}
        </div>
      </CardContent>
    </Card>
  )
}
