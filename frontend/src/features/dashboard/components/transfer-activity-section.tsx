import { useState } from "react"
import {
  Activity,
  AlertCircle,
  CheckCircle2,
  Clock3,
  RefreshCw,
  ShieldAlert,
} from "lucide-react"

import { useTransferDashboardSummary } from "@/features/transfers/hooks/useTransferDashboardSummary"
import type {
  TransferDashboardSummary,
} from "@/features/transfers/api/transfers.api"

import { Button } from "@/components/ui/button"
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card"

const RANGE_PRESETS = [
  { days: 7, label: "7 gün" },
  { days: 30, label: "30 gün" },
  { days: 90, label: "90 gün" },
  { days: 365, label: "1 yıl" },
] as const

type RangeDays = (typeof RANGE_PRESETS)[number]["days"]

type DailyItem =
  NonNullable<TransferDashboardSummary["daily"]>[number]

type ChartSeries = {
  key:
    | "completedTransfers"
    | "unsuccessfulTransfers"
    | "inProgressTransfers"
  label: string
  color: string
}

const SERIES: ChartSeries[] = [
  {
    key: "completedTransfers",
    label: "Tamamlandı",
    color: "var(--chart-1)",
  },
  {
    key: "unsuccessfulTransfers",
    label: "Başarısız / telafi",
    color: "var(--chart-3)",
  },
  {
    key: "inProgressTransfers",
    label: "Devam ediyor",
    color: "var(--chart-4)",
  },
]

const WIDTH = 760
const HEIGHT = 270

const MARGIN = {
  top: 18,
  right: 18,
  bottom: 42,
  left: 55,
}

const PLOT_WIDTH =
  WIDTH - MARGIN.left - MARGIN.right

const PLOT_HEIGHT =
  HEIGHT - MARGIN.top - MARGIN.bottom

const PLOT_BOTTOM =
  MARGIN.top + PLOT_HEIGHT

function getIstanbulDate(): string {
  const parts = new Intl.DateTimeFormat("en-GB", {
    timeZone: "Europe/Istanbul",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).formatToParts(new Date())

  const values = new Map(
    parts.map((part) => [part.type, part.value]),
  )

  return [
    values.get("year"),
    values.get("month"),
    values.get("day"),
  ].join("-")
}

function shiftDate(value: string, days: number): string {
  const date = new Date(`${value}T00:00:00.000Z`)

  date.setUTCDate(date.getUTCDate() + days)

  return date.toISOString().slice(0, 10)
}

function formatCount(value: number | undefined): string {
  return new Intl.NumberFormat("tr-TR").format(value ?? 0)
}

function formatShortDate(value: string | undefined): string {
  if (!value) {
    return "—"
  }

  const [, month, day] = value.split("-")

  return `${day}.${month}`
}

function createYAxisScale(maxValue: number) {
  const roughStep = Math.max(1, maxValue) / 4

  const magnitude = Math.pow(
    10,
    Math.floor(Math.log10(roughStep)),
  )

  const normalized = roughStep / magnitude

  const multiplier =
    normalized <= 1
      ? 1
      : normalized <= 2
        ? 2
        : normalized <= 3
          ? 3
          : normalized <= 5
            ? 5
            : 10

  const step = Math.max(1, multiplier * magnitude)

  return {
    max: step * 4,
    ticks: Array.from(
      { length: 5 },
      (_, index) => index * step,
    ),
  }
}

function DailyTransferChart({
  items,
}: {
  items: DailyItem[]
}) {
  const maxValue = Math.max(
    1,
    ...items.map((item) => item.totalTransfers ?? 0),
  )

  const scale = createYAxisScale(maxValue)

  const ticks = scale.ticks.map((value) => ({
    value,
    y:
      PLOT_BOTTOM -
      (value / scale.max) * PLOT_HEIGHT,
  }))

  const bandWidth =
    items.length > 0
      ? PLOT_WIDTH / items.length
      : PLOT_WIDTH

  const barWidth = Math.max(
    1,
    Math.min(22, bandWidth * 0.7),
  )

  const xTickIndexes = [
    ...new Set(
      [0, 0.25, 0.5, 0.75, 1].map((ratio) =>
        Math.round((items.length - 1) * ratio),
      ),
    ),
  ].filter((index) => index >= 0)

  return (
    <svg
      viewBox={`0 0 ${WIDTH} ${HEIGHT}`}
      className="h-auto max-h-72 w-full"
      role="img"
      aria-label="Günlük bankalar arası transfer grafiği"
    >
      <title>Günlük transfer aktivitesi</title>

      {ticks.map((tick) => (
        <g key={tick.value}>
          <line
            x1={MARGIN.left}
            x2={WIDTH - MARGIN.right}
            y1={tick.y}
            y2={tick.y}
            stroke="var(--border)"
            strokeDasharray="4 4"
          />

          <text
            x={MARGIN.left - 10}
            y={tick.y + 4}
            textAnchor="end"
            fill="var(--muted-foreground)"
            fontSize="11"
          >
            {formatCount(tick.value)}
          </text>
        </g>
      ))}

      {items.map((item, index) => {
        const centerX =
          MARGIN.left + (index + 0.5) * bandWidth

        const values = SERIES.map((series) => ({
          ...series,
          value: Math.max(0, item[series.key] ?? 0),
        }))

        let currentBottom = PLOT_BOTTOM

        return (
          <g key={item.transferDate ?? index}>
            {values.map((series) => {
              const barHeight =
                (series.value / scale.max) * PLOT_HEIGHT

              currentBottom -= barHeight

              return (
                <rect
                  key={series.key}
                  x={centerX - barWidth / 2}
                  y={currentBottom}
                  width={barWidth}
                  height={barHeight}
                  fill={series.color}
                  rx={1}
                >
                  <title>
                    {formatShortDate(item.transferDate)}
                    {" · "}
                    {series.label}
                    {": "}
                    {formatCount(series.value)}
                  </title>
                </rect>
              )
            })}
          </g>
        )
      })}

      {xTickIndexes.map((index) => {
        const item = items[index]

        if (!item) {
          return null
        }

        const x =
          MARGIN.left + (index + 0.5) * bandWidth

        return (
          <text
            key={`${item.transferDate}-${index}`}
            x={x}
            y={HEIGHT - 12}
            textAnchor="middle"
            fill="var(--muted-foreground)"
            fontSize="11"
          >
            {formatShortDate(item.transferDate)}
          </text>
        )
      })}
    </svg>
  )
}

function StatusDistribution({
  summary,
}: {
  summary: TransferDashboardSummary
}) {
  const totals = summary.totals

  const total = totals?.totalTransfers ?? 0

  const items = [
    {
      label: "Tamamlandı",
      value: totals?.completedTransfers ?? 0,
      color: "var(--chart-1)",
      icon: CheckCircle2,
    },
    {
      label: "Başarısız / telafi edilen",
      value: totals?.unsuccessfulTransfers ?? 0,
      color: "var(--chart-3)",
      icon: ShieldAlert,
    },
    {
      label: "Devam eden",
      value: totals?.inProgressTransfers ?? 0,
      color: "var(--chart-4)",
      icon: Clock3,
    },
  ]

  return (
    <Card className="min-w-0 shadow-none">
      <CardHeader>
        <CardTitle className="text-base">
          İşlem durumu dağılımı
        </CardTitle>

        <CardDescription>
          Seçilen tarih aralığındaki toplam {formatCount(total)} transfer.
        </CardDescription>
      </CardHeader>

      <CardContent className="space-y-5">
        <div
          className="flex h-3 overflow-hidden rounded-full bg-muted"
          role="img"
          aria-label="Transfer durumlarının toplam içindeki oranları"
        >
          {items.map((item) => (
            <div
              key={item.label}
              style={{
                width: total > 0
                  ? `${(item.value / total) * 100}%`
                  : "0%",
                backgroundColor: item.color,
              }}
            />
          ))}
        </div>

        {items.map((item) => {
          const Icon = item.icon

          const percentage =
            total > 0
              ? Math.round((item.value / total) * 100)
              : 0

          return (
            <div
              key={item.label}
              className="flex items-center justify-between gap-3"
            >
              <div className="flex min-w-0 items-center gap-2">
                <Icon
                  className="size-4 shrink-0"
                  style={{ color: item.color }}
                />

                <span className="truncate text-sm text-muted-foreground">
                  {item.label}
                </span>
              </div>

              <div className="shrink-0 text-right">
                <span className="text-sm font-semibold tabular-nums">
                  {formatCount(item.value)}
                </span>

                <span className="ml-2 text-xs text-muted-foreground">
                  %{percentage}
                </span>
              </div>
            </div>
          )
        })}

        {total === 0 && (
          <p className="text-xs text-muted-foreground">
            Bu tarih aralığında henüz transfer bulunmuyor.
          </p>
        )}
      </CardContent>
    </Card>
  )
}

export function TransferActivitySection() {
  const [rangeDays, setRangeDays] = useState<RangeDays>(30)

  const toDate = getIstanbulDate()

  const fromDate = shiftDate(
    toDate,
    -(rangeDays - 1),
  )

  const dashboardQuery = useTransferDashboardSummary({
    fromDate,
    toDate,
  })

  const summary = dashboardQuery.data

  const dailyItems = summary?.daily ?? []

  return (
    <section className="space-y-4">
      <div className="flex flex-col justify-between gap-3 sm:flex-row sm:items-end">
        <div>
          <p className="text-xs font-semibold tracking-[0.16em] text-primary">
            ANALİTİK
          </p>

          <h2 className="mt-1 text-base font-semibold">
            Bankalar Arası Transfer Aktivitesi
          </h2>

          <p className="mt-1 max-w-2xl text-xs leading-5 text-muted-foreground">
            Saga üzerinden gerçekleştirilen transferlerin günlük hacmi
            ve güncel işlem durumları.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          {RANGE_PRESETS.map((preset) => (
            <Button
              key={preset.days}
              type="button"
              size="sm"
              variant={
                rangeDays === preset.days
                  ? "default"
                  : "outline"
              }
              aria-pressed={rangeDays === preset.days}
              onClick={() => setRangeDays(preset.days)}
            >
              {preset.label}
            </Button>
          ))}

          <Button
            type="button"
            variant="ghost"
            size="icon"
            aria-label="Transfer grafiğini yenile"
            disabled={dashboardQuery.isFetching}
            onClick={() => void dashboardQuery.refetch()}
          >
            <RefreshCw
              className={`size-4 ${
                dashboardQuery.isFetching ? "animate-spin" : ""
              }`}
            />
          </Button>
        </div>
      </div>

      <p className="text-[11px] text-muted-foreground">
        {fromDate.split("-").reverse().join(".")}
        {" — "}
        {toDate.split("-").reverse().join(".")}
        {" · "}
        Banka içi hesap transferleri bu grafiğe dahil değildir.
      </p>

      {dashboardQuery.isPending ? (
        <Card className="shadow-none">
          <CardContent className="flex min-h-56 items-center justify-center gap-3">
            <RefreshCw className="size-4 animate-spin text-muted-foreground" />
            <p className="text-sm text-muted-foreground">
              Transfer istatistikleri yükleniyor...
            </p>
          </CardContent>
        </Card>
      ) : dashboardQuery.isError ? (
        <Card className="border-destructive/30 shadow-none">
          <CardContent className="flex min-h-48 flex-col items-center justify-center px-6 py-8 text-center">
            <AlertCircle className="mb-3 size-7 text-destructive" />

            <p className="text-sm font-semibold">
              Transfer istatistikleri yüklenemedi
            </p>

            <p className="mt-2 text-xs text-muted-foreground">
              Dashboard API isteği başarısız oldu.
              Servislerin çalıştığını kontrol edip tekrar deneyin.
            </p>

            <Button
              className="mt-4"
              size="sm"
              variant="outline"
              disabled={dashboardQuery.isFetching}
              onClick={() => void dashboardQuery.refetch()}
            >
              Tekrar Dene
            </Button>
          </CardContent>
        </Card>
      ) : summary ? (
        <div className="grid gap-4 xl:grid-cols-[minmax(0,1.4fr)_minmax(280px,0.6fr)]">
          <Card className="min-w-0 shadow-none">
            <CardHeader>
              <CardTitle className="flex items-center gap-2 text-base">
                <Activity className="size-5 text-primary" />
                Günlük transfer hacmi
              </CardTitle>

              <CardDescription>
                Günlük oluşturulan transferlerin güncel durumlarına göre dağılımı.
              </CardDescription>
            </CardHeader>

            <CardContent className="space-y-4">
              {(summary.totals?.totalTransfers ?? 0) === 0 ? (
                <div className="flex min-h-48 items-center justify-center text-center text-sm text-muted-foreground">
                  Bu tarih aralığında transfer bulunmuyor.
                </div>
              ) : (
                <DailyTransferChart items={dailyItems} />
              )}

              <div className="flex flex-wrap gap-x-5 gap-y-2">
                {SERIES.map((series) => (
                  <div
                    key={series.key}
                    className="flex items-center gap-2 text-xs text-muted-foreground"
                  >
                    <span
                      className="size-2.5 rounded-sm"
                      style={{ backgroundColor: series.color }}
                    />

                    {series.label}
                  </div>
                ))}
              </div>
            </CardContent>
          </Card>

          <StatusDistribution summary={summary} />
        </div>
      ) : null}
    </section>
  )
}
