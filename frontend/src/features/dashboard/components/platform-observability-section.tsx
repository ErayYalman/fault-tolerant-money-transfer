import {
  Activity,
  AlertCircle,
  CheckCircle2,
  CircleX,
  Database,
  ExternalLink,
  RefreshCw,
  Server,
  ShieldAlert,
  Workflow,
} from "lucide-react"

import {
  ApiAuthenticationError,
  ApiError,
  ApiNetworkError,
  ApiTimeoutError,
} from "@/lib/api/api-error"

import {
  type PlatformMetricSample,
  type PlatformObservabilityResponse,
} from "@/features/dashboard/api/platform-observability.api"

import { usePlatformObservability } from "@/features/dashboard/hooks/usePlatformObservability"

import { Button } from "@/components/ui/button"

import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card"

import { Skeleton } from "@/components/ui/skeleton"

const SERVICE_PRESENTATIONS: Record<
  string,
  { label: string; description: string }
> = {
  "transfer-service": {
    label: "Transfer Service",
    description: "Saga orkestrasyonu",
  },
  "payment-service-a": {
    label: "Payment Service A",
    description: "Bank A işlemleri",
  },
  "payment-service-b": {
    label: "Payment Service B",
    description: "Bank B işlemleri",
  },
  "reconciliation-service": {
    label: "Reconciliation Service",
    description: "T+1 mutabakat",
  },
  "api-gateway": {
    label: "API Gateway",
    description: "API erişim katmanı",
  },
  keycloak: {
    label: "Keycloak",
    description: "Kimlik ve rol yönetimi",
  },
}

const EXPORTER_PRESENTATIONS: Record<string, string> = {
  "kafka-exporter": "Kafka Exporter",
  "redis-exporter": "Redis Exporter",
}

function getSamples(
  snapshot: PlatformObservabilityResponse | undefined,
  key: string,
): PlatformMetricSample[] {
  return snapshot?.metrics[key]?.samples ?? []
}

function isMetricAvailable(
  snapshot: PlatformObservabilityResponse | undefined,
  key: string,
): boolean {
  return snapshot?.metrics[key]?.available === true
}

function sumMetric(
  snapshot: PlatformObservabilityResponse | undefined,
  key: string,
): number | undefined {
  if (!isMetricAvailable(snapshot, key)) {
    return undefined
  }

  return getSamples(snapshot, key).reduce(
    (total, sample) => total + sample.value,
    0,
  )
}

function formatCount(value: number | undefined): string {
  if (value === undefined || !Number.isFinite(value)) {
    return "—"
  }

  return new Intl.NumberFormat("tr-TR", {
    maximumFractionDigits: 0,
  }).format(value)
}

function formatDecimal(value: number | undefined): string {
  if (value === undefined || !Number.isFinite(value)) {
    return "—"
  }

  return new Intl.NumberFormat("tr-TR", {
    maximumFractionDigits: 2,
  }).format(value)
}

function formatBytes(value: number | undefined): string {
  if (value === undefined || !Number.isFinite(value)) {
    return "—"
  }

  return `${formatDecimal(value / 1024 / 1024)} MiB`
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
    timeStyle: "medium",
    timeZone: "Europe/Istanbul",
  }).format(date)
}

function getQueryErrorMessage(error: unknown): string {
  if (error instanceof ApiAuthenticationError) {
    return "Oturum doğrulanamadı. Yeniden giriş yaparak tekrar deneyin."
  }

  if (error instanceof ApiNetworkError) {
    return "API Gateway servisine ulaşılamadı. Servisin çalıştığını kontrol edin."
  }

  if (error instanceof ApiTimeoutError) {
    return "Gözlem isteği zamanında yanıt vermedi."
  }

  if (error instanceof ApiError) {
    if (error.status === 401) {
      return "Oturumunuz doğrulanamadı."
    }

    if (error.status === 403) {
      return "Bu ekrana erişmek için ADMIN rolü gerekiyor."
    }

    if (error.status >= 500) {
      return "Platform gözlem API'si şu anda yanıt veremiyor."
    }
  }

  return "Platform verileri alınırken beklenmeyen bir hata oluştu."
}

function StateIndicator({
  healthy,
  label,
}: {
  healthy: boolean
  label: string
}) {
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-xs font-medium ${
        healthy
          ? "bg-primary/10 text-primary"
          : "bg-destructive/10 text-destructive"
      }`}
    >
      {healthy ? (
        <CheckCircle2 className="size-3.5" />
      ) : (
        <CircleX className="size-3.5" />
      )}
      {label}
    </span>
  )
}

function MetricCard({
  title,
  value,
  description,
  icon: Icon,
}: {
  title: string
  value: string
  description: string
  icon: React.ComponentType<{ className?: string }>
}) {
  return (
    <Card className="border-border/70 shadow-sm">
      <CardContent className="flex items-center gap-4">
        <div className="flex size-11 shrink-0 items-center justify-center rounded-xl bg-primary/10 text-primary">
          <Icon className="size-5" />
        </div>

        <div className="min-w-0">
          <p className="text-sm text-muted-foreground">
            {title}
          </p>

          <p className="mt-1 text-2xl font-semibold tabular-nums">
            {value}
          </p>

          <p className="mt-1 text-xs text-muted-foreground">
            {description}
          </p>
        </div>
      </CardContent>
    </Card>
  )
}

function OutboxSection({
  snapshot,
}: {
  snapshot: PlatformObservabilityResponse
}) {
  const pendingAvailable = isMetricAvailable(
    snapshot,
    "outboxPendingMessages",
  )

  const ageAvailable = isMetricAvailable(
    snapshot,
    "outboxOldestPendingAgeSeconds",
  )

  const rows = new Map<
    string,
    { service: string; pending: number; oldestAge: number }
  >()

  for (const sample of getSamples(snapshot, "outboxPendingMessages")) {
    const service = sample.labels.service

    if (!service) {
      continue
    }

    rows.set(service, {
      service,
      pending: sample.value,
      oldestAge: 0,
    })
  }

  for (const sample of getSamples(
    snapshot,
    "outboxOldestPendingAgeSeconds",
  )) {
    const service = sample.labels.service

    if (!service) {
      continue
    }

    const existing = rows.get(service) ?? {
      service,
      pending: 0,
      oldestAge: 0,
    }

    existing.oldestAge = sample.value
    rows.set(service, existing)
  }

  const outboxRows = [...rows.values()].sort((a, b) =>
    a.service.localeCompare(b.service),
  )

  return (
    <Card className="border-border/70 shadow-sm">
      <CardHeader className="border-b border-border/70 bg-muted/20">
        <CardTitle className="flex items-center gap-2 text-base">
          <Database className="size-5 text-primary" />
          Outbox Durumu
        </CardTitle>

        <CardDescription>
          Servislerin veritabanlarında yayınlanmayı bekleyen olayları.
        </CardDescription>
      </CardHeader>

      {!pendingAvailable || !ageAvailable ? (
        <CardContent>
          <p className="py-6 text-center text-sm text-muted-foreground">
            Outbox metriklerinin bir kısmı alınamadı.
          </p>
        </CardContent>
      ) : outboxRows.length === 0 ? (
        <CardContent>
          <p className="py-6 text-center text-sm text-muted-foreground">
            Outbox metrikleri henüz veri döndürmedi.
          </p>
        </CardContent>
      ) : (
        <CardContent className="space-y-3">
          {outboxRows.map((row) => (
            <div
              key={row.service}
              className="grid gap-2 rounded-lg border border-border/70 p-3 sm:grid-cols-[1.4fr_0.7fr_1fr] sm:items-center"
            >
              <div>
                <p className="text-sm font-medium">
                  {SERVICE_PRESENTATIONS[row.service]?.label ?? row.service}
                </p>

                <p className="text-xs text-muted-foreground">
                  {SERVICE_PRESENTATIONS[row.service]?.description ?? "Outbox"}
                </p>
              </div>

              <div>
                <p className="text-xs text-muted-foreground">
                  Bekleyen mesaj
                </p>

                <p className="mt-1 text-sm font-semibold tabular-nums">
                  {formatCount(row.pending)}
                </p>
              </div>

              <div>
                <p className="text-xs text-muted-foreground">
                  En eski bekleyen mesaj
                </p>

                <p className="mt-1 text-sm font-semibold tabular-nums">
                  {formatDecimal(row.oldestAge)} saniye
                </p>
              </div>
            </div>
          ))}
        </CardContent>
      )}
    </Card>
  )
}

function KafkaSection({
  snapshot,
}: {
  snapshot: PlatformObservabilityResponse
}) {
  const available = isMetricAvailable(
    snapshot,
    "kafkaConsumerGroupLag",
  )

  const rows = getSamples(snapshot, "kafkaConsumerGroupLag")
    .filter((sample) => sample.labels.consumergroup)
    .sort((a, b) => b.value - a.value)

  return (
    <Card className="border-border/70 shadow-sm">
      <CardHeader className="border-b border-border/70 bg-muted/20">
        <CardTitle className="flex items-center gap-2 text-base">
          <Activity className="size-5 text-primary" />
          Kafka Consumer Group Lag
        </CardTitle>

        <CardDescription>
          Consumer gruplarının henüz tüketmediği mesajlara ilişkin
          yaklaşık offset farkı.
        </CardDescription>
      </CardHeader>

      {!available ? (
        <CardContent>
          <p className="py-6 text-center text-sm text-muted-foreground">
            Kafka lag metrikleri alınamadı.
          </p>
        </CardContent>
      ) : rows.length === 0 ? (
        <CardContent>
          <p className="py-6 text-center text-sm text-muted-foreground">
            Henüz gösterilebilecek consumer lag serisi bulunmuyor.
          </p>
        </CardContent>
      ) : (
        <CardContent className="space-y-3">
          {rows.slice(0, 8).map((sample, index) => (
            <div
              key={`${sample.labels.consumergroup}-${sample.labels.topic ?? "all"}-${index}`}
              className="grid gap-2 rounded-lg border border-border/70 p-3 sm:grid-cols-[1.2fr_1fr_0.7fr] sm:items-center"
            >
              <div>
                <p className="text-sm font-medium">
                  {sample.labels.consumergroup}
                </p>

                <p className="text-xs text-muted-foreground">
                  Consumer group
                </p>
              </div>

              <div>
                <p className="text-sm font-medium">
                  {sample.labels.topic ?? "Tüm topic'ler"}
                </p>

                <p className="text-xs text-muted-foreground">
                  Topic
                </p>
              </div>

              <div>
                <p className="text-xs text-muted-foreground">
                  Yaklaşık lag
                </p>

                <p className="text-sm font-semibold tabular-nums">
                  {formatCount(sample.value)}
                </p>
              </div>
            </div>
          ))}

          {rows.length > 8 && (
            <p className="text-xs text-muted-foreground">
              İlk 8 kayıt gösteriliyor. Diğer kayıtlar Grafana
              dashboard'unda incelenebilir.
            </p>
          )}
        </CardContent>
      )}
    </Card>
  )
}

function ReconciliationSection({
  snapshot,
}: {
  snapshot: PlatformObservabilityResponse
}) {
  const statuses = getSamples(
    snapshot,
    "reconciliationRunsByStatus",
  )

  const types = getSamples(
    snapshot,
    "reconciliationRunsByType",
  )

  const statusLabels: Record<string, string> = {
    running: "Çalışıyor",
    completed: "Tamamlandı",
    failed: "Başarısız",
  }

  const typeLabels: Record<string, string> = {
    scheduled: "Zamanlanmış",
    manual: "Manuel",
  }

  return (
    <Card className="border-border/70 shadow-sm">
      <CardHeader className="border-b border-border/70 bg-muted/20">
        <CardTitle className="flex items-center gap-2 text-base">
          <Workflow className="size-5 text-primary" />
          Mutabakat Durumu
        </CardTitle>

        <CardDescription>
          Tamamlanan, devam eden ve başarısız mutabakat çalışma kayıtları.
        </CardDescription>
      </CardHeader>

      <CardContent className="grid gap-6 sm:grid-cols-2">
        <div className="space-y-3">
          <p className="text-sm font-semibold">
            Çalışma durumları
          </p>

          {!isMetricAvailable(snapshot, "reconciliationRunsByStatus") ? (
            <p className="text-xs text-muted-foreground">
              Durum metrikleri alınamadı.
            </p>
          ) : statuses.length === 0 ? (
            <p className="text-xs text-muted-foreground">
              Henüz mutabakat çalışması bulunmuyor.
            </p>
          ) : (
            statuses.map((sample) => {
              const status = sample.labels.status ?? "unknown"

              return (
                <div
                  key={status}
                  className="flex items-center justify-between rounded-lg bg-muted/40 px-3 py-2"
                >
                  <span className="text-sm">
                    {statusLabels[status] ?? status}
                  </span>

                  <span className="text-sm font-semibold tabular-nums">
                    {formatCount(sample.value)}
                  </span>
                </div>
              )
            })
          )}
        </div>

        <div className="space-y-3">
          <p className="text-sm font-semibold">
            Çalışma türleri
          </p>

          {!isMetricAvailable(snapshot, "reconciliationRunsByType") ? (
            <p className="text-xs text-muted-foreground">
              Tür metrikleri alınamadı.
            </p>
          ) : types.length === 0 ? (
            <p className="text-xs text-muted-foreground">
              Henüz mutabakat türü verisi bulunmuyor.
            </p>
          ) : (
            types.map((sample) => {
              const type = sample.labels.type ?? "unknown"

              return (
                <div
                  key={type}
                  className="flex items-center justify-between rounded-lg bg-muted/40 px-3 py-2"
                >
                  <span className="text-sm">
                    {typeLabels[type] ?? type}
                  </span>

                  <span className="text-sm font-semibold tabular-nums">
                    {formatCount(sample.value)}
                  </span>
                </div>
              )
            })
          )}
        </div>
      </CardContent>
    </Card>
  )
}

function getSourceStatusPresentation(
  status: PlatformObservabilityResponse["sourceStatus"],
) {
  switch (status) {
    case "AVAILABLE":
      return {
        label: "Tüm veri kaynakları erişilebilir",
        className: "border-primary/30 bg-primary/5 text-primary",
      }

    case "DEGRADED":
      return {
        label: "Bazı veri kaynakları yanıt vermiyor",
        className: "border-amber-500/30 bg-amber-500/5 text-amber-800",
      }

    case "UNAVAILABLE":
      return {
        label: "Prometheus verilerine erişilemiyor",
        className: "border-destructive/30 bg-destructive/5 text-destructive",
      }
  }
}

export function PlatformObservabilitySection() {
  const query = usePlatformObservability()
  const snapshot = query.data

  const serviceSamples = getSamples(snapshot, "serviceHealth")
  const exporterSamples = getSamples(snapshot, "monitoringExporters")

  const healthyServices = serviceSamples.filter(
    (sample) => sample.value === 1,
  ).length

  const totalOutboxPending = sumMetric(
    snapshot,
    "outboxPendingMessages",
  )

  const totalKafkaLag = sumMetric(
    snapshot,
    "kafkaConsumerGroupLag",
  )

  const redisSample = getSamples(snapshot, "redisStatus")[0]
  const redisAvailable = isMetricAvailable(snapshot, "redisStatus")

  const kafkaBrokers = sumMetric(snapshot, "kafkaBrokers")

  const reconciliationTransfers = sumMetric(
    snapshot,
    "reconciliationTransfersChecked",
  )

  const reconciliationDiscrepancies = sumMetric(
    snapshot,
    "reconciliationDiscrepanciesFound",
  )

  const reconciliationAnomalies = sumMetric(
    snapshot,
    "reconciliationAnomaliesFound",
  )

  const sourcePresentation = snapshot
    ? getSourceStatusPresentation(snapshot.sourceStatus)
    : undefined

  if (query.isPending) {
    return (
      <section className="space-y-4">
        <div className="space-y-2">
          <Skeleton className="h-6 w-64" />
          <Skeleton className="h-4 w-96 max-w-full" />
        </div>

        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
          {Array.from({ length: 4 }, (_, index) => (
            <Skeleton key={index} className="h-28" />
          ))}
        </div>

        <Skeleton className="h-64" />
      </section>
    )
  }

  if (query.isError && !snapshot) {
    return (
      <section className="space-y-4">
        <div>
          <h2 className="text-lg font-semibold">
            Platform Gözlem ve Dayanıklılık Merkezi
          </h2>

          <p className="mt-1 text-sm text-muted-foreground">
            Canlı servis ve altyapı metrikleri.
          </p>
        </div>

        <Card className="border-destructive/30 shadow-none">
          <CardContent className="flex flex-col items-start gap-3 py-6 sm:flex-row sm:items-center sm:justify-between">
            <div className="flex items-start gap-3">
              <AlertCircle className="mt-0.5 size-5 shrink-0 text-destructive" />

              <div>
                <p className="text-sm font-semibold">
                  Gözlem verileri yüklenemedi
                </p>

                <p className="mt-1 text-xs text-muted-foreground">
                  {getQueryErrorMessage(query.error)}
                </p>
              </div>
            </div>

            <Button
              size="sm"
              variant="outline"
              onClick={() => void query.refetch()}
              disabled={query.isFetching}
            >
              <RefreshCw
                className={`size-4 ${query.isFetching ? "animate-spin" : ""}`}
              />
              Tekrar Dene
            </Button>
          </CardContent>
        </Card>
      </section>
    )
  }

  if (!snapshot) {
    return null
  }

  return (
    <section className="space-y-4">
      <div className="flex flex-col justify-between gap-3 sm:flex-row sm:items-end">
        <div className="space-y-2">
          <p className="text-xs font-semibold tracking-[0.16em] text-primary">
            PLATFORM OBSERVABILITY
          </p>

          <h2 className="text-lg font-semibold tracking-tight sm:text-xl">
            Platform Gözlem ve Dayanıklılık Merkezi
          </h2>

          <p className="max-w-3xl text-sm leading-6 text-muted-foreground">
            Uygulama servislerinin, Saga işlemlerinin, mesajlaşma
            altyapısının ve mutabakat süreçlerinin canlı durumunu izleyin.
          </p>
        </div>

        <div className="flex flex-wrap gap-2">
          <Button
            size="sm"
            variant="outline"
            render={
              <a
                href="http://localhost:3000"
                target="_blank"
                rel="noreferrer"
              />
            }
          >
            <ExternalLink className="size-4" />
            Grafana'yı Aç
          </Button>

          <Button
            size="sm"
            variant="outline"
            onClick={() => void query.refetch()}
            disabled={query.isFetching}
          >
            <RefreshCw
              className={`size-4 ${query.isFetching ? "animate-spin" : ""}`}
            />
            Yenile
          </Button>
        </div>
      </div>

      {sourcePresentation && (
        <div
          role="status"
          className={`flex flex-col gap-2 rounded-xl border p-3 text-sm sm:flex-row sm:items-center sm:justify-between ${sourcePresentation.className}`}
        >
          <span className="font-medium">
            {sourcePresentation.label}
          </span>

          <span className="text-xs opacity-80">
            Son kontrol: {formatDateTime(snapshot.checkedAt)}
          </span>
        </div>
      )}

      {query.isRefetchError && (
        <div
          role="status"
          className="rounded-lg border border-amber-500/30 bg-amber-500/5 p-3 text-xs text-muted-foreground"
        >
          Son yenileme başarısız oldu. Son başarılı sorgunun verileri
          gösterilmeye devam ediyor.
        </div>
      )}

      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <MetricCard
          title="Uygulama Servisleri"
          value={
            isMetricAvailable(snapshot, "serviceHealth")
              ? `${healthyServices} / ${serviceSamples.length}`
              : "—"
          }
          description="Prometheus scrape sağlık durumu"
          icon={Server}
        />

        <MetricCard
          title="Bekleyen Outbox"
          value={formatCount(totalOutboxPending)}
          description="Tüm servislerdeki PENDING mesajlar"
          icon={Database}
        />

        <MetricCard
          title="Kafka Consumer Lag"
          value={formatCount(totalKafkaLag)}
          description="Consumer gruplarının toplam yaklaşık lag değeri"
          icon={Activity}
        />

        <MetricCard
          title="Kafka Broker"
          value={formatCount(kafkaBrokers)}
          description="Erişilebilir broker sayısı"
          icon={Workflow}
        />
      </div>

      <Card className="border-border/70 shadow-sm">
        <CardHeader className="border-b border-border/70 bg-muted/20">
          <CardTitle className="flex items-center gap-2 text-base">
            <Server className="size-5 text-primary" />
            Servis Sağlığı
          </CardTitle>

          <CardDescription>
            Uygulama servislerinin Prometheus üzerinden gözlemlenebilirliği.
            DOWN durumu, scrape başarısızlığını gösterir.
          </CardDescription>
        </CardHeader>

        <CardContent className="grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
          {serviceSamples.length === 0 ? (
            <p className="py-4 text-sm text-muted-foreground">
              Servis sağlık verisi bulunmuyor.
            </p>
          ) : (
            serviceSamples.map((sample, index) => {
              const job = sample.labels.job ?? `service-${index}`
              const presentation = SERVICE_PRESENTATIONS[job]
              const healthy = sample.value === 1

              return (
                <div
                  key={job}
                  className="flex items-center justify-between gap-3 rounded-lg border border-border/70 p-3"
                >
                  <div className="min-w-0">
                    <p className="truncate text-sm font-medium">
                      {presentation?.label ?? job}
                    </p>

                    <p className="mt-1 text-xs text-muted-foreground">
                      {presentation?.description ?? "Uygulama servisi"}
                    </p>
                  </div>

                  <StateIndicator
                    healthy={healthy}
                    label={healthy ? "UP" : "DOWN"}
                  />
                </div>
              )
            })
          )}
        </CardContent>
      </Card>

      <div className="grid gap-4 xl:grid-cols-2">
        <Card className="border-border/70 shadow-sm">
          <CardHeader className="border-b border-border/70 bg-muted/20">
            <CardTitle className="text-base">
              İzleme Bileşenleri
            </CardTitle>

            <CardDescription>
              Kafka ve Redis exporter erişilebilirliği.
            </CardDescription>
          </CardHeader>

          <CardContent className="space-y-3">
            {!isMetricAvailable(snapshot, "monitoringExporters") ? (
              <p className="text-sm text-muted-foreground">
                Exporter metrikleri alınamadı.
              </p>
            ) : exporterSamples.length === 0 ? (
              <p className="text-sm text-muted-foreground">
                Exporter verisi bulunmuyor.
              </p>
            ) : (
              exporterSamples.map((sample, index) => {
                const job = sample.labels.job ?? `exporter-${index}`
                const healthy = sample.value === 1

                return (
                  <div
                    key={job}
                    className="flex items-center justify-between rounded-lg border border-border/70 p-3"
                  >
                    <div>
                      <p className="text-sm font-medium">
                        {EXPORTER_PRESENTATIONS[job] ?? job}
                      </p>

                      <p className="mt-1 text-xs text-muted-foreground">
                        Prometheus scrape
                      </p>
                    </div>

                    <StateIndicator
                      healthy={healthy}
                      label={healthy ? "UP" : "DOWN"}
                    />
                  </div>
                )
              })
            )}
          </CardContent>
        </Card>

        <Card className="border-border/70 shadow-sm">
          <CardHeader className="border-b border-border/70 bg-muted/20">
            <CardTitle className="text-base">
              Redis Durumu
            </CardTitle>

            <CardDescription>
              API Gateway rate limiting altyapısının bağlantısı.
            </CardDescription>
          </CardHeader>

          <CardContent className="space-y-4">
            <div className="flex items-center justify-between">
              <span className="text-sm text-muted-foreground">
                Redis bağlantısı
              </span>

              {!redisAvailable || !redisSample ? (
                <span className="text-xs text-muted-foreground">
                  Veri alınamadı
                </span>
              ) : (
                <StateIndicator
                  healthy={redisSample.value === 1}
                  label={redisSample.value === 1 ? "Bağlı" : "Erişilemiyor"}
                />
              )}
            </div>

            <div className="flex items-center justify-between">
              <span className="text-sm text-muted-foreground">
                Bağlı istemci
              </span>

              <span className="text-sm font-semibold tabular-nums">
                {formatCount(
                  sumMetric(snapshot, "redisConnectedClients"),
                )}
              </span>
            </div>

            <div className="flex items-center justify-between">
              <span className="text-sm text-muted-foreground">
                Kullanılan bellek
              </span>

              <span className="text-sm font-semibold tabular-nums">
                {formatBytes(
                  sumMetric(snapshot, "redisMemoryUsedBytes"),
                )}
              </span>
            </div>

            <p className="text-xs leading-5 text-muted-foreground">
              Redis yalnızca API Gateway rate limiting için kullanılır.
              Saga koordinasyonu veya T+1 mutabakat Redis'e bağlı değildir.
            </p>
          </CardContent>
        </Card>
      </div>

      <div className="grid gap-4 xl:grid-cols-2">
        <OutboxSection snapshot={snapshot} />
        <KafkaSection snapshot={snapshot} />
      </div>

      <ReconciliationSection snapshot={snapshot} />

      <Card className="border-border/70 shadow-sm">
        <CardHeader className="border-b border-border/70 bg-muted/20">
          <CardTitle className="flex items-center gap-2 text-base">
            <ShieldAlert className="size-5 text-primary" />
            Mutabakat Genel Toplamları
          </CardTitle>

          <CardDescription>
            Tamamlanmış mutabakat çalışmalarından gelen birikimli sayaçlar.
          </CardDescription>
        </CardHeader>

        <CardContent className="grid gap-4 sm:grid-cols-3">
          <div>
            <p className="text-xs text-muted-foreground">
              Kontrol edilen transfer
            </p>

            <p className="mt-1 text-2xl font-semibold tabular-nums">
              {formatCount(reconciliationTransfers)}
            </p>
          </div>

          <div>
            <p className="text-xs text-muted-foreground">
              Tespit edilen uyuşmazlık
            </p>

            <p className="mt-1 text-2xl font-semibold tabular-nums">
              {formatCount(reconciliationDiscrepancies)}
            </p>
          </div>

          <div>
            <p className="text-xs text-muted-foreground">
              Tespit edilen anomali
            </p>

            <p className="mt-1 text-2xl font-semibold tabular-nums">
              {formatCount(reconciliationAnomalies)}
            </p>
          </div>
        </CardContent>
      </Card>
    </section>
  )
}
