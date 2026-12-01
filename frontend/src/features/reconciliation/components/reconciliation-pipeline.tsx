import {
  ArrowRight,
  BrainCircuit,
  CalendarDays,
  CheckCircle2,
  Database,
  FileCheck2,
  ListChecks,
  MinusCircle,
  TriangleAlert,
  XCircle,
  type LucideIcon,
} from "lucide-react"

import type { ReconciliationRunDetails } from "@/features/reconciliation/api/reconciliation.api"

import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card"

type PipelineState =
  | "COMPLETED"
  | "PARTIAL"
  | "FAILED"
  | "NOT_REQUIRED"
  | "NOT_RUN"
  | "UNKNOWN"

interface PipelineMetric {
  label: string
  value: string
}

interface PipelineStage {
  number: string
  title: string
  description: string
  icon: LucideIcon
  state: PipelineState
  stateLabel: string
  metrics: PipelineMetric[]
  details?: string[]
}

const STATE_PRESENTATIONS: Record<
  PipelineState,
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
  PARTIAL: {
    label: "Kısmi",
    className: "border-amber-500/30 bg-amber-500/10 text-amber-800",
    icon: TriangleAlert,
  },
  FAILED: {
    label: "Başarısız",
    className: "border-destructive/30 bg-destructive/10 text-destructive",
    icon: XCircle,
  },
  NOT_REQUIRED: {
    label: "Gerekmedi",
    className: "border-border bg-muted text-muted-foreground",
    icon: MinusCircle,
  },
  NOT_RUN: {
    label: "Çalıştırılmadı",
    className: "border-border bg-muted text-muted-foreground",
    icon: MinusCircle,
  },
  UNKNOWN: {
    label: "Bilinmiyor",
    className: "border-border bg-muted text-muted-foreground",
    icon: MinusCircle,
  },
}

const RULE_LABELS: Record<string, string> = {
  MISSING_CREDIT: "Eksik alacak",
  AMOUNT_MISMATCH: "Tutar uyuşmazlığı",
  STATUS_MISMATCH: "Durum uyuşmazlığı",
}

function formatCount(value: number | undefined): string {
  return new Intl.NumberFormat("tr-TR").format(value ?? 0)
}

function formatDateTime(value: string | undefined): string {
  if (!value) {
    return "—"
  }

  const date = new Date(value)

  if (Number.isNaN(date.getTime())) {
    return "—"
  }

  return new Intl.DateTimeFormat("tr-TR", {
    dateStyle: "medium",
    timeStyle: "short",
    timeZone: "Europe/Istanbul",
  }).format(date)
}

function formatBusinessDate(value: string | undefined): string {
  if (!value) {
    return "—"
  }

  const parts = value.split("-")

  if (parts.length !== 3) {
    return value
  }

  return `${parts[2]}.${parts[1]}.${parts[0]}`
}

function getAnomalyStage(run: ReconciliationRunDetails): {
  state: PipelineState
  label: string
  description: string
} {
  const summary = run.anomalySummary

  switch (summary?.status) {
    case "COMPLETED":
      return {
        state: "COMPLETED",
        label: "Tamamlandı",
        description:
          "Uygun transferlerin tamamı Isolation Forest modeliyle skorlandı.",
      }

    case "PARTIAL":
      return {
        state: "PARTIAL",
        label: "Kısmen tamamlandı",
        description:
          "Bazı skorlama istekleri başarısız oldu. Başarılı sonuçlar korunarak rapora kaydedildi.",
      }

    case "UNAVAILABLE":
      return {
        state: "FAILED",
        label: "Kullanılamıyor",
        description:
          "Skorlama denemeleri yapıldı ancak başarılı bir skor alınamadı.",
      }

    case "NOT_REQUIRED":
      return {
        state: "NOT_REQUIRED",
        label: "Gerekmedi",
        description:
          "Skorlamaya uygun transfer bulunmadığı için ML servisine istek gönderilmedi.",
      }

    case "NOT_RUN":
      return {
        state: "NOT_RUN",
        label: "Çalıştırılmadı",
        description:
          "Bu mutabakat çalışması için ML skorlama işlemi yürütülmedi.",
      }

    default:
      return {
        state: "UNKNOWN",
        label: "Bilinmiyor",
        description:
          "API yanıtında ML skorlama durumu bulunmuyor.",
      }
  }
}

function buildRuleMetrics(
  run: ReconciliationRunDetails,
): PipelineMetric[] {
  const counts = new Map<string, number>()

  for (const discrepancy of run.discrepancies ?? []) {
    const ruleCode = discrepancy.ruleCode ?? "UNKNOWN"

    counts.set(
      ruleCode,
      (counts.get(ruleCode) ?? 0) + 1,
    )
  }

  const metrics: PipelineMetric[] = [
    {
      label: "Toplam uyuşmazlık",
      value: formatCount(run.discrepanciesFound),
    },
  ]

  for (const [ruleCode, count] of counts) {
    metrics.push({
      label: RULE_LABELS[ruleCode] ?? ruleCode,
      value: formatCount(count),
    })
  }

  if (counts.size === 0) {
    metrics.push({
      label: "Kural sonucu",
      value: "Uyuşmazlık bulunmadı",
    })
  }

  return metrics
}

function buildStages(
  run: ReconciliationRunDetails,
): PipelineStage[] {
  const anomaly = getAnomalyStage(run)
  const anomalySummary = run.anomalySummary

  const modelVersions = anomalySummary?.modelVersions ?? []

  return [
    {
      number: "01",
      title: "İş günü ve kapsam",
      description:
        "Mutabakatın incelenen takvim günü ve tarih aralığı belirlenir.",
      icon: CalendarDays,
      state: "COMPLETED",
      stateLabel: "Hazırlandı",
      metrics: [
        {
          label: "İş günü",
          value: formatBusinessDate(run.businessDate),
        },
        {
          label: "Dönem başlangıcı",
          value: formatDateTime(run.periodStart),
        },
        {
          label: "Dönem bitişi",
          value: formatDateTime(run.periodEnd),
        },
      ],
    },
    {
      number: "02",
      title: "Veri toplama",
      description:
        "Transfer ve banka ledger verileri salt okunur HTTP API'leri üzerinden alınır.",
      icon: Database,
      state: "COMPLETED",
      stateLabel: "Alındı",
      metrics: [
        {
          label: "Transfer kaydı",
          value: formatCount(run.transfersChecked),
        },
        {
          label: "Veri kaynakları",
          value: "Transfer + Bank A + Bank B",
        },
        {
          label: "Erişim yöntemi",
          value: "HTTP · Salt okunur",
        },
      ],
      details: [
        "Transfer Service kayıtları",
        "Payment Service A ledger kayıtları",
        "Payment Service B ledger kayıtları",
      ],
    },
    {
      number: "03",
      title: "Kural tabanlı kontrol",
      description:
        "Transfer durumları ve banka ledger hareketleri mutabakat kurallarıyla karşılaştırılır.",
      icon: ListChecks,
      state: "COMPLETED",
      stateLabel: "Kontrol edildi",
      metrics: buildRuleMetrics(run),
    },
    {
      number: "04",
      title: "ML anomali skorlama",
      description:
        "Skorlamaya uygun transferler Isolation Forest modeline gönderilir.",
      icon: BrainCircuit,
      state: anomaly.state,
      stateLabel: anomaly.label,
      metrics: [
        {
          label: "Skorlama denemesi",
          value: formatCount(anomalySummary?.attemptedCount),
        },
        {
          label: "Başarılı skor",
          value: formatCount(anomalySummary?.scoredCount),
        },
        {
          label: "Başarısız deneme",
          value: formatCount(anomalySummary?.failedCount),
        },
        {
          label: "Anomali işareti",
          value: formatCount(anomalySummary?.anomalyCount),
        },
      ],
      details: [
        anomaly.description,
        ...modelVersions.map((version) => `Model: ${version}`),
      ],
    },
    {
      number: "05",
      title: "Sonuçların kaydedilmesi",
      description:
        "Mutabakat çalışma kaydı, uyuşmazlıklar ve elde edilen anomali skorları saklanır.",
      icon: FileCheck2,
      state: "COMPLETED",
      stateLabel: "Kaydedildi",
      metrics: [
        {
          label: "Run ID",
          value: run.runId ?? "—",
        },
        {
          label: "Başlangıç",
          value: formatDateTime(run.startedAt),
        },
        {
          label: "Bitiş",
          value: formatDateTime(run.finishedAt),
        },
        {
          label: "Çalışma durumu",
          value: run.status ?? "—",
        },
      ],
    },
  ]
}

function PipelineStateBadge({
  state,
  label,
}: {
  state: PipelineState
  label: string
}) {
  const presentation = STATE_PRESENTATIONS[state]
  const Icon = presentation.icon

  return (
    <span
      className={`inline-flex w-fit items-center gap-1.5 rounded-full border px-2.5 py-1 text-xs font-medium ${presentation.className}`}
    >
      <Icon className="size-3.5" />
      {label}
    </span>
  )
}

function PipelineStageCard({
  stage,
  isLast,
}: {
  stage: PipelineStage
  isLast: boolean
}) {
  const Icon = stage.icon

  return (
    <Card className="relative border-border/70 shadow-none">
      <CardContent className="space-y-4 p-4">
        <div className="flex items-center justify-between gap-2">
          <div className="flex size-9 items-center justify-center rounded-lg bg-primary/10 text-primary">
            <Icon className="size-5" />
          </div>

          <span className="text-xs font-semibold tracking-widest text-muted-foreground">
            {stage.number}
          </span>
        </div>

        <div className="space-y-2">
          <h3 className="text-sm font-semibold">
            {stage.title}
          </h3>

          <PipelineStateBadge
            state={stage.state}
            label={stage.stateLabel}
          />

          <p className="text-xs leading-5 text-muted-foreground">
            {stage.description}
          </p>
        </div>

        <div className="space-y-2 border-t border-border/70 pt-3">
          {stage.metrics.map((metric) => (
            <div
              key={metric.label}
              className="flex flex-col gap-0.5"
            >
              <p className="text-[11px] text-muted-foreground">
                {metric.label}
              </p>

              <p className="break-all text-xs font-semibold tabular-nums">
                {metric.value}
              </p>
            </div>
          ))}
        </div>

        {stage.details && stage.details.length > 0 && (
          <div className="space-y-1 border-t border-border/70 pt-3">
            {stage.details.map((detail) => (
              <p
                key={detail}
                className="text-[11px] leading-5 text-muted-foreground"
              >
                · {detail}
              </p>
            ))}
          </div>
        )}
      </CardContent>

      {!isLast && (
        <ArrowRight className="absolute -right-3 top-7 z-10 hidden size-5 text-muted-foreground 2xl:block" />
      )}
    </Card>
  )
}

export function ReconciliationPipeline({
  run,
}: {
  run: ReconciliationRunDetails
}) {
  if (run.status !== "COMPLETED") {
    return (
      <Card className="border-border/70 shadow-none">
        <CardHeader>
          <CardTitle className="flex items-center gap-2 text-base">
            <TriangleAlert className="size-5 text-amber-600" />
            Mutabakat işlem hattı
          </CardTitle>

          <CardDescription>
            Bu çalışma tamamlanmadığı için alt aşamaların sonuçları
            görsel olarak oluşturulmadı.
          </CardDescription>
        </CardHeader>

        <CardContent className="space-y-3">
          <PipelineStateBadge
            state={run.status === "FAILED" ? "FAILED" : "UNKNOWN"}
            label={
              run.status === "FAILED"
                ? "Çalışma başarısız"
                : "Çalışma tamamlanmadı"
            }
          />

          {run.errorMessage && (
            <p className="rounded-lg bg-muted/40 p-3 text-xs leading-5 text-muted-foreground">
              {run.errorMessage}
            </p>
          )}

          <p className="text-xs leading-5 text-muted-foreground">
            API hata oluşan alt aşamayı ayrı olarak belirtmediği için
            başarısızlık belirli bir veri kaynağına veya kurala atanmadı.
          </p>
        </CardContent>
      </Card>
    )
  }

  const stages = buildStages(run)

  return (
    <section className="space-y-4">
      <div className="space-y-1">
        <p className="text-xs font-semibold tracking-[0.16em] text-primary">
          RECONCILIATION PIPELINE
        </p>

        <h3 className="text-lg font-semibold tracking-tight">
          T+1 Mutabakat İşlem Hattı
        </h3>

        <p className="max-w-3xl text-sm leading-6 text-muted-foreground">
          Transfer verilerinin toplanmasından kural kontrollerine ve
          ML anomali skorlamasına kadar tamamlanan çalışma sonuçları.
        </p>
      </div>

      <div className="grid gap-3 md:grid-cols-2 2xl:grid-cols-5">
        {stages.map((stage, index) => (
          <PipelineStageCard
            key={stage.number}
            stage={stage}
            isLast={index === stages.length - 1}
          />
        ))}
      </div>

      <div className="rounded-lg border border-border/70 bg-muted/20 p-3">
        <p className="text-xs leading-5 text-muted-foreground">
          Bu görselleştirme tamamlanmış mutabakat çalışmasının kalıcı
          sonuçlarından oluşturulur. Alt aşamalara ait ayrı zaman
          damgaları API tarafından sunulmadığından aşama süreleri veya
          canlı ilerleme yüzdesi gösterilmez. ML anomali skoru kalibre
          edilmiş bir olasılık değildir.
        </p>
      </div>
    </section>
  )
}
