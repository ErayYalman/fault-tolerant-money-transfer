import { useState } from "react"
import {
  Activity,
  ArrowRight,
  ChartLine,
  Database,
  KeyRound,
  Network,
  RadioTower,
  Server,
  Workflow,
  type LucideIcon,
} from "lucide-react"

import {
  type PlatformMetricSample,
  type PlatformObservabilityResponse,
} from "@/features/dashboard/api/platform-observability.api"

import { usePlatformObservability } from "@/features/dashboard/hooks/usePlatformObservability"

import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card"

import { Skeleton } from "@/components/ui/skeleton"

type TopologyStatus =
  | "UP"
  | "DOWN"
  | "DEGRADED"
  | "UNKNOWN"

type TopologyNodeId =
  | "keycloak"
  | "api-gateway"
  | "redis"
  | "transfer-service"
  | "kafka"
  | "payment-service-a"
  | "payment-service-b"
  | "reconciliation-service"
  | "prometheus"
  | "kafka-exporter"
  | "redis-exporter"

interface TopologyMetric {
  label: string
  value: string
}

interface TopologyNode {
  id: TopologyNodeId
  title: string
  technology: string
  description: string
  icon: LucideIcon
  status: TopologyStatus
  statusDetail: string
  metrics: TopologyMetric[]
}

interface ServiceSpecification {
  id: TopologyNodeId
  title: string
  technology: string
  description: string
  icon: LucideIcon
  job: string
}

const STATUS_PRESENTATION: Record<
  TopologyStatus,
  {
    label: string
    className: string
    dotClassName: string
  }
> = {
  UP: {
    label: "UP",
    className: "border-emerald-500/30 bg-emerald-500/10 text-emerald-700",
    dotClassName: "bg-emerald-500",
  },
  DOWN: {
    label: "DOWN",
    className: "border-destructive/30 bg-destructive/10 text-destructive",
    dotClassName: "bg-destructive",
  },
  DEGRADED: {
    label: "Kısmi sorun",
    className: "border-amber-500/30 bg-amber-500/10 text-amber-800",
    dotClassName: "bg-amber-500",
  },
  UNKNOWN: {
    label: "Bilinmiyor",
    className: "border-border bg-muted text-muted-foreground",
    dotClassName: "bg-muted-foreground",
  },
}

const SERVICE_SPECIFICATIONS: ServiceSpecification[] = [
  {
    id: "api-gateway",
    title: "API Gateway",
    technology: "Spring Cloud Gateway",
    description:
      "İstemci isteklerini yönlendirir, JWT doğrulaması ve rate limiting uygular.",
    icon: Network,
    job: "api-gateway",
  },
  {
    id: "keycloak",
    title: "Keycloak",
    technology: "Identity Provider",
    description:
      "Kullanıcı kimlik doğrulamasını, OIDC akışını ve rol yönetimini sağlar.",
    icon: KeyRound,
    job: "keycloak",
  },
  {
    id: "transfer-service",
    title: "Transfer Service",
    technology: "Spring Boot",
    description:
      "Transfer yaşam döngüsünü, Saga orkestrasyonunu ve telafi adımlarını yönetir.",
    icon: Workflow,
    job: "transfer-service",
  },
  {
    id: "payment-service-a",
    title: "Payment Service A",
    technology: "Spring Boot",
    description:
      "Bank A hesap ve bakiye işlemlerini, debit ve compensation adımlarını yürütür.",
    icon: Server,
    job: "payment-service-a",
  },
  {
    id: "payment-service-b",
    title: "Payment Service B",
    technology: "Quarkus",
    description:
      "Bank B hesap, kredi ve ledger işlemlerini yürütür.",
    icon: Server,
    job: "payment-service-b",
  },
  {
    id: "reconciliation-service",
    title: "Reconciliation Service",
    technology: "Spring Boot",
    description:
      "T+1 mutabakatını, kural kontrollerini ve anomali analiz sürecini yönetir.",
    icon: Activity,
    job: "reconciliation-service",
  },
]

const TOPOLOGY_GROUPS: {
  title: string
  description: string
  nodeIds: TopologyNodeId[]
  connections: string[]
}[] = [
  {
    title: "Kimlik ve API erişim katmanı",
    description: "Kimlik doğrulama, API erişimi ve rate limiting altyapısı.",
    nodeIds: [
      "keycloak",
      "api-gateway",
      "redis",
    ],
    connections: [
      "API Gateway ↔ Keycloak · JWT doğrulama ve kimlik bilgisi",
      "API Gateway → Redis · rate limiting",
    ],
  },
  {
    title: "Transfer ve event-driven işlem akışı",
    description: "Saga orkestrasyonu ve bankalar arasındaki asenkron iletişim.",
    nodeIds: [
      "transfer-service",
      "kafka",
      "payment-service-a",
      "payment-service-b",
    ],
    connections: [
      "API Gateway → Transfer Service · HTTP",
      "Transfer Service → Kafka · Saga komutları ve olayları",
      "Kafka ↔ Payment A / Payment B ↔ Kafka · asenkron işlem ve sonuç akışı",
    ],
  },
  {
    title: "T+1 mutabakat",
    description: "Transfer ve banka ledger verilerinin karşılaştırılması.",
    nodeIds: [
      "reconciliation-service",
    ],
    connections: [
      "Reconciliation → Transfer / Payment A / Payment B · salt okunur HTTP veri erişimi",
    ],
  },
  {
    title: "Gözlem ve izleme altyapısı",
    description: "Prometheus metrik toplama ve exporter bileşenleri.",
    nodeIds: [
      "prometheus",
      "kafka-exporter",
      "redis-exporter",
    ],
    connections: [
      "Prometheus ← Uygulama servisleri · sağlık ve uygulama metrikleri",
      "Kafka Exporter → Prometheus",
      "Redis Exporter → Prometheus",
    ],
  },
]

function getSamples(
  snapshot: PlatformObservabilityResponse,
  key: string,
): PlatformMetricSample[] {
  return snapshot.metrics[key]?.samples ?? []
}

function isMetricAvailable(
  snapshot: PlatformObservabilityResponse,
  key: string,
): boolean {
  return snapshot.metrics[key]?.available === true
}

function formatNumber(value: number | undefined): string {
  if (value === undefined || !Number.isFinite(value)) {
    return "—"
  }

  return new Intl.NumberFormat("tr-TR", {
    maximumFractionDigits: 2,
  }).format(value)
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

function getServiceHealth(
  snapshot: PlatformObservabilityResponse,
  job: string,
): {
  status: TopologyStatus
  detail: string
  sample?: PlatformMetricSample
} {
  if (!isMetricAvailable(snapshot, "serviceHealth")) {
    return {
      status: "UNKNOWN",
      detail: "Prometheus servis sağlık sorgusu alınamadı.",
    }
  }

  const sample = getSamples(snapshot, "serviceHealth")
    .find((item) => item.labels.job === job)

  if (!sample) {
    return {
      status: "UNKNOWN",
      detail:
        "Sorgu başarılı ancak bu servis için aktif Prometheus ölçümü bulunamadı.",
    }
  }

  if (sample.value === 1) {
    return {
      status: "UP",
      detail: "Prometheus target scrape işlemi başarılı.",
      sample,
    }
  }

  if (sample.value === 0) {
    return {
      status: "DOWN",
      detail:
        "Prometheus target scrape başarısız. Bu değer servis sağlık ölçümünü gösterir.",
      sample,
    }
  }

  return {
    status: "UNKNOWN",
    detail: "Prometheus beklenmeyen bir sağlık değeri döndürdü.",
    sample,
  }
}

function getExporterHealth(
  snapshot: PlatformObservabilityResponse,
  job: string,
): {
  status: TopologyStatus
  detail: string
  sample?: PlatformMetricSample
} {
  if (!isMetricAvailable(snapshot, "monitoringExporters")) {
    return {
      status: "UNKNOWN",
      detail: "Exporter sağlık sorgusu alınamadı.",
    }
  }

  const sample = getSamples(snapshot, "monitoringExporters")
    .find((item) => item.labels.job === job)

  if (!sample) {
    return {
      status: "UNKNOWN",
      detail: "Exporter için aktif Prometheus ölçümü bulunamadı.",
    }
  }

  return sample.value === 1
    ? {
        status: "UP",
        detail: "Exporter Prometheus tarafından başarılı şekilde scrape ediliyor.",
        sample,
      }
    : {
        status: "DOWN",
        detail: "Exporter Prometheus scrape işlemi başarısız.",
        sample,
      }
}

function createServiceNode(
  snapshot: PlatformObservabilityResponse,
  specification: ServiceSpecification,
): TopologyNode {
  const health = getServiceHealth(snapshot, specification.job)

  return {
    id: specification.id,
    title: specification.title,
    technology: specification.technology,
    description: specification.description,
    icon: specification.icon,
    status: health.status,
    statusDetail: health.detail,
    metrics: [
      {
        label: "Prometheus up",
        value:
          health.sample === undefined
            ? "Ölçüm yok"
            : formatNumber(health.sample.value),
      },
      {
        label: "Son ölçüm",
        value: formatDateTime(health.sample?.sampledAt),
      },
    ],
  }
}

function createKafkaNode(
  snapshot: PlatformObservabilityResponse,
): TopologyNode {
  const exporter = getExporterHealth(snapshot, "kafka-exporter")
  const brokerMetricAvailable = isMetricAvailable(snapshot, "kafkaBrokers")
  const brokerSamples = getSamples(snapshot, "kafkaBrokers")

  const brokerCount = brokerMetricAvailable
    ? brokerSamples.reduce((total, sample) => total + sample.value, 0)
    : undefined

  let status: TopologyStatus = "UNKNOWN"
  let statusDetail =
    "Kafka broker ölçümü alınamadığı için broker sağlığı doğrulanamıyor."

  if (brokerCount !== undefined && brokerSamples.length > 0) {
    if (brokerCount <= 0) {
      status = "DOWN"
      statusDetail = "Exporter ölçümünde erişilebilir broker sayısı sıfır."
    } else if (exporter.status === "DOWN") {
      status = "DEGRADED"
      statusDetail =
        "Broker ölçümü mevcut ancak Kafka Exporter scrape işlemi başarısız."
    } else {
      status = "UP"
      statusDetail =
        "Kafka broker ölçümünde erişilebilir broker bulunuyor."
    }
  } else if (exporter.status === "DOWN") {
    status = "DEGRADED"
    statusDetail =
      "Kafka Exporter erişilemiyor. Broker durumu doğrudan doğrulanamıyor."
  }

  const lagAvailable = isMetricAvailable(
    snapshot,
    "kafkaConsumerGroupLag",
  )

  const totalLag = lagAvailable
    ? getSamples(snapshot, "kafkaConsumerGroupLag")
        .reduce((total, sample) => total + sample.value, 0)
    : undefined

  return {
    id: "kafka",
    title: "Apache Kafka",
    technology: "Kafka 4 · KRaft",
    description:
      "Transfer ve banka servisleri arasındaki asenkron komut ve sonuç olaylarını taşır.",
    icon: RadioTower,
    status,
    statusDetail,
    metrics: [
      {
        label: "Broker sayısı",
        value:
          brokerCount === undefined
            ? "Ölçüm yok"
            : formatNumber(brokerCount),
      },
      {
        label: "Kafka Exporter",
        value: STATUS_PRESENTATION[exporter.status].label,
      },
      {
        label: "Consumer Group Lag",
        value:
          totalLag === undefined
            ? "Ölçüm yok"
            : formatNumber(totalLag),
      },
    ],
  }
}

function createRedisNode(
  snapshot: PlatformObservabilityResponse,
): TopologyNode {
  const available = isMetricAvailable(snapshot, "redisStatus")
  const sample = getSamples(snapshot, "redisStatus")[0]

  let status: TopologyStatus = "UNKNOWN"
  let statusDetail =
    "Redis bağlantı ölçümü alınamadığı için durumu doğrulanamıyor."

  if (available && sample) {
    if (sample.value === 1) {
      status = "UP"
      statusDetail = "Redis bağlantı ölçümü başarılı."
    } else if (sample.value === 0) {
      status = "DOWN"
      statusDetail = "Redis bağlantı ölçümü başarısız."
    }
  }

  const clientsAvailable = isMetricAvailable(
    snapshot,
    "redisConnectedClients",
  )

  const connectedClients = clientsAvailable
    ? getSamples(snapshot, "redisConnectedClients")
        .reduce((total, item) => total + item.value, 0)
    : undefined

  const memoryAvailable = isMetricAvailable(
    snapshot,
    "redisMemoryUsedBytes",
  )

  const memoryBytes = memoryAvailable
    ? getSamples(snapshot, "redisMemoryUsedBytes")
        .reduce((total, item) => total + item.value, 0)
    : undefined

  return {
    id: "redis",
    title: "Redis",
    technology: "Rate Limiting",
    description:
      "API Gateway transfer istekleri için kullanıcı bazlı rate limiting altyapısını sağlar.",
    icon: Database,
    status,
    statusDetail,
    metrics: [
      {
        label: "redis_up",
        value: sample ? formatNumber(sample.value) : "Ölçüm yok",
      },
      {
        label: "Bağlı istemci",
        value:
          connectedClients === undefined
            ? "Ölçüm yok"
            : formatNumber(connectedClients),
      },
      {
        label: "Kullanılan bellek",
        value:
          memoryBytes === undefined
            ? "Ölçüm yok"
            : `${formatNumber(memoryBytes / 1024 / 1024)} MiB`,
      },
    ],
  }
}

function createMonitoringSourceNode(
  snapshot: PlatformObservabilityResponse,
): TopologyNode {
  const status: TopologyStatus =
    snapshot.sourceStatus === "AVAILABLE"
      ? "UP"
      : snapshot.sourceStatus === "DEGRADED"
        ? "DEGRADED"
        : "DOWN"

  return {
    id: "prometheus",
    title: "Prometheus",
    technology: "Metrik sorgu kaynağı",
    description:
      "Servis, Kafka ve Redis ölçümlerinin sorgulandığı metrik kaynağıdır.",
    icon: ChartLine,
    status,
    statusDetail:
      snapshot.sourceStatus === "AVAILABLE"
        ? "Platform gözlem sorgularının tamamı yanıt verdi."
        : snapshot.sourceStatus === "DEGRADED"
          ? "Platform gözlem sorgularının bir kısmı yanıt vermedi."
          : "Platform gözlem sorgularından yanıt alınamadı.",
    metrics: [
      {
        label: "Sorgu kaynağı durumu",
        value: snapshot.sourceStatus,
      },
      {
        label: "Son kontrol",
        value: formatDateTime(snapshot.checkedAt),
      },
    ],
  }
}

function createExporterNode(
  snapshot: PlatformObservabilityResponse,
  job: "kafka-exporter" | "redis-exporter",
): TopologyNode {
  const health = getExporterHealth(snapshot, job)
  const isKafka = job === "kafka-exporter"

  return {
    id: isKafka ? "kafka-exporter" : "redis-exporter",
    title: isKafka ? "Kafka Exporter" : "Redis Exporter",
    technology: "Prometheus Exporter",
    description: isKafka
      ? "Kafka broker ve consumer group metriklerini Prometheus'a sunar."
      : "Redis bağlantı, istemci ve bellek metriklerini Prometheus'a sunar.",
    icon: Activity,
    status: health.status,
    statusDetail: health.detail,
    metrics: [
      {
        label: "Prometheus up",
        value:
          health.sample === undefined
            ? "Ölçüm yok"
            : formatNumber(health.sample.value),
      },
      {
        label: "Son ölçüm",
        value: formatDateTime(health.sample?.sampledAt),
      },
    ],
  }
}

function buildTopologyNodes(
  snapshot: PlatformObservabilityResponse,
): Record<TopologyNodeId, TopologyNode> {
  const serviceNodes = SERVICE_SPECIFICATIONS.map(
    (specification) => createServiceNode(snapshot, specification),
  )

  const serviceNodeMap = Object.fromEntries(
    serviceNodes.map((node) => [node.id, node]),
  ) as Record<
    | "api-gateway"
    | "keycloak"
    | "transfer-service"
    | "payment-service-a"
    | "payment-service-b"
    | "reconciliation-service",
    TopologyNode
  >

  return {
    ...serviceNodeMap,
    kafka: createKafkaNode(snapshot),
    redis: createRedisNode(snapshot),
    prometheus: createMonitoringSourceNode(snapshot),
    "kafka-exporter": createExporterNode(snapshot, "kafka-exporter"),
    "redis-exporter": createExporterNode(snapshot, "redis-exporter"),
  }
}

function StatusIndicator({
  status,
}: {
  status: TopologyStatus
}) {
  const presentation = STATUS_PRESENTATION[status]

  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-xs font-medium ${presentation.className}`}
    >
      <span
        className={`size-1.5 rounded-full ${presentation.dotClassName}`}
      />
      {presentation.label}
    </span>
  )
}

function TopologyNodeCard({
  node,
  selected,
  onSelect,
}: {
  node: TopologyNode
  selected: boolean
  onSelect: (id: TopologyNodeId) => void
}) {
  const Icon = node.icon

  return (
    <button
      type="button"
      aria-pressed={selected}
      onClick={() => onSelect(node.id)}
      className={`flex min-w-0 flex-col gap-3 rounded-xl border p-3 text-left transition-colors ${
        selected
          ? "border-primary bg-primary/5 ring-1 ring-primary/30"
          : "border-border/70 bg-card hover:border-primary/40 hover:bg-muted/30"
      }`}
    >
      <div className="flex items-start justify-between gap-2">
        <div className="flex size-9 shrink-0 items-center justify-center rounded-lg bg-muted text-foreground">
          <Icon className="size-4" />
        </div>

        <StatusIndicator status={node.status} />
      </div>

      <div className="min-w-0">
        <p className="truncate text-sm font-semibold">
          {node.title}
        </p>

        <p className="mt-1 truncate text-xs text-muted-foreground">
          {node.technology}
        </p>
      </div>
    </button>
  )
}

function TopologyGroup({
  title,
  description,
  nodeIds,
  connections,
  nodes,
  selectedNodeId,
  onSelectNode,
}: {
  title: string
  description: string
  nodeIds: TopologyNodeId[]
  connections: string[]
  nodes: Record<TopologyNodeId, TopologyNode>
  selectedNodeId: TopologyNodeId
  onSelectNode: (id: TopologyNodeId) => void
}) {
  return (
    <Card className="border-border/70 shadow-none">
      <CardHeader className="pb-3">
        <CardTitle className="text-base">
          {title}
        </CardTitle>

        <CardDescription>
          {description}
        </CardDescription>
      </CardHeader>

      <CardContent className="space-y-4">
        <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
          {nodeIds.map((nodeId) => (
            <TopologyNodeCard
              key={nodeId}
              node={nodes[nodeId]}
              selected={selectedNodeId === nodeId}
              onSelect={onSelectNode}
            />
          ))}
        </div>

        <div className="flex flex-wrap gap-2">
          {connections.map((connection) => (
            <div
              key={connection}
              className="inline-flex items-center gap-2 rounded-lg bg-muted/50 px-3 py-2 text-xs leading-5 text-muted-foreground"
            >
              <ArrowRight className="size-3.5 shrink-0 text-primary" />
              {connection}
            </div>
          ))}
        </div>
      </CardContent>
    </Card>
  )
}

function SelectedNodeDetails({
  node,
}: {
  node: TopologyNode
}) {
  const Icon = node.icon

  return (
    <Card className="border-primary/20 shadow-none">
      <CardHeader className="flex flex-row items-start justify-between gap-3 border-b border-border/70 bg-muted/20">
        <div className="flex min-w-0 items-start gap-3">
          <div className="flex size-10 shrink-0 items-center justify-center rounded-xl bg-primary/10 text-primary">
            <Icon className="size-5" />
          </div>

          <div className="min-w-0">
            <CardTitle className="text-base">
              {node.title}
            </CardTitle>

            <CardDescription className="mt-1">
              {node.technology}
            </CardDescription>
          </div>
        </div>

        <StatusIndicator status={node.status} />
      </CardHeader>

      <CardContent className="space-y-4 pt-4">
        <p className="text-sm leading-6 text-muted-foreground">
          {node.description}
        </p>

        <div className="rounded-lg bg-muted/40 p-3">
          <p className="text-xs font-semibold">
            Durum açıklaması
          </p>

          <p className="mt-1 text-xs leading-5 text-muted-foreground">
            {node.statusDetail}
          </p>
        </div>

        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
          {node.metrics.map((metric) => (
            <div
              key={metric.label}
              className="rounded-lg border border-border/70 p-3"
            >
              <p className="text-xs text-muted-foreground">
                {metric.label}
              </p>

              <p className="mt-1 break-words text-sm font-semibold tabular-nums">
                {metric.value}
              </p>
            </div>
          ))}
        </div>
      </CardContent>
    </Card>
  )
}

export function SystemTopologySection() {
  const query = usePlatformObservability()
  const [selectedNodeId, setSelectedNodeId] =
    useState<TopologyNodeId>("transfer-service")

  const snapshot = query.data

  if (query.isPending) {
    return (
      <section className="space-y-4">
        <div className="space-y-2">
          <Skeleton className="h-6 w-64" />
          <Skeleton className="h-4 w-96 max-w-full" />
        </div>

        <Skeleton className="h-40" />
        <Skeleton className="h-40" />
        <Skeleton className="h-40" />
      </section>
    )
  }

  if (query.isError && !snapshot) {
    return (
      <section className="space-y-3">
        <div>
          <h2 className="text-lg font-semibold">
            Canlı Sistem Topolojisi
          </h2>

          <p className="mt-1 text-sm text-muted-foreground">
            Sistem bileşenlerinin mimari bağlantıları ve sağlık durumları.
          </p>
        </div>

        <Card className="border-destructive/30 shadow-none">
          <CardContent className="py-6">
            <p className="text-sm font-semibold">
              Topoloji verileri yüklenemedi.
            </p>

            <p className="mt-1 text-xs text-muted-foreground">
              API Gateway ve platform gözlem servisinin çalıştığını kontrol edin.
            </p>
          </CardContent>
        </Card>
      </section>
    )
  }

  if (!snapshot) {
    return null
  }

  const nodes = buildTopologyNodes(snapshot)
  const selectedNode = nodes[selectedNodeId]

  return (
    <section className="space-y-4">
      <div className="flex flex-col justify-between gap-3 sm:flex-row sm:items-end">
        <div className="space-y-2">
          <p className="text-xs font-semibold tracking-[0.16em] text-primary">
            LIVE SYSTEM TOPOLOGY
          </p>

          <h2 className="text-lg font-semibold tracking-tight sm:text-xl">
            Canlı Sistem Topolojisi
          </h2>

          <p className="max-w-3xl text-sm leading-6 text-muted-foreground">
            Dağıtık sistem bileşenlerini, aralarındaki iletişim akışlarını
            ve ölçülebilen servis sağlıklarını inceleyin. Detaylarını görmek
            istediğiniz bileşeni seçin.
          </p>
        </div>

        <div className="text-xs text-muted-foreground">
          Son kontrol: {formatDateTime(snapshot.checkedAt)}
          {query.isFetching && (
            <span className="ml-2 text-primary">
              · Güncelleniyor
            </span>
          )}
        </div>
      </div>

      {query.isRefetchError && (
        <div
          role="status"
          className="rounded-lg border border-amber-500/30 bg-amber-500/5 p-3 text-xs text-muted-foreground"
        >
          Son yenileme başarısız oldu. Son başarılı sorgunun verileri gösteriliyor.
        </div>
      )}

      <div className="flex flex-wrap gap-2">
        {(["UP", "DOWN", "DEGRADED", "UNKNOWN"] as const).map(
          (status) => (
            <StatusIndicator key={status} status={status} />
          ),
        )}
      </div>

      <div className="space-y-4">
        {TOPOLOGY_GROUPS.map((group) => (
          <TopologyGroup
            key={group.title}
            {...group}
            nodes={nodes}
            selectedNodeId={selectedNodeId}
            onSelectNode={setSelectedNodeId}
          />
        ))}
      </div>

      <SelectedNodeDetails node={selectedNode} />

      <p className="text-xs leading-5 text-muted-foreground">
        Not: UP/DOWN/DEGRADED/UNKNOWN değerleri mevcut Prometheus sağlık
        ölçümlerini gösterir.
      </p>
    </section>
  )
}
