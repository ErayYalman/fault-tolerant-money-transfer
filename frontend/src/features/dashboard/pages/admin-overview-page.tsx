import {
  Activity,
  ArrowUpRight,
  ClipboardList,
  Database,
  GitBranch,
  Network,
  PlayCircle,
  Search,
  ShieldAlert,
  Workflow,
  type LucideIcon,
} from "lucide-react"
import { Link } from "react-router"

import { Button } from "@/components/ui/button"
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card"

interface AdminAccessCardProps {
  title: string
  description: string
  icon: LucideIcon
  href: string
  actionLabel: string
}

function AdminAccessCard({
  title,
  description,
  icon: Icon,
  href,
  actionLabel,
}: AdminAccessCardProps) {
  return (
    <Card className="shadow-none">
      <CardHeader className="space-y-3">
        <div className="flex size-11 items-center justify-center rounded-xl bg-primary/10 text-primary">
          <Icon className="size-5" />
        </div>

        <CardTitle className="text-base">{title}</CardTitle>

        <CardDescription className="leading-6">
          {description}
        </CardDescription>
      </CardHeader>

      <CardContent>
        <Button
          className="w-full"
          variant="outline"
          render={<Link to={href} />}
        >
          {actionLabel}
          <ArrowUpRight className="size-4" />
        </Button>
      </CardContent>
    </Card>
  )
}

interface ArchitectureCardProps {
  title: string
  description: string
  icon: LucideIcon
  components: string[]
}

function ArchitectureCard({
  title,
  description,
  icon: Icon,
  components,
}: ArchitectureCardProps) {
  return (
    <Card className="shadow-none">
      <CardHeader className="space-y-3">
        <div className="flex size-10 items-center justify-center rounded-xl bg-muted text-foreground">
          <Icon className="size-5" />
        </div>

        <CardTitle className="text-base">{title}</CardTitle>

        <CardDescription className="leading-6">
          {description}
        </CardDescription>
      </CardHeader>

      <CardContent>
        <ul className="space-y-2">
          {components.map((component) => (
            <li
              key={component}
              className="flex items-start gap-2 text-xs leading-5 text-muted-foreground"
            >
              <span className="mt-1.5 size-1.5 shrink-0 rounded-full bg-primary/70" />
              {component}
            </li>
          ))}
        </ul>
      </CardContent>
    </Card>
  )
}

export function AdminOverviewPage() {
  return (
    <div className="space-y-8">
      <section className="space-y-2">
        <p className="text-xs font-semibold tracking-[0.16em] text-primary">
          PLATFORM YÖNETİMİ
        </p>

        <h1 className="text-2xl font-semibold tracking-tight sm:text-3xl">
          Platform Yönetimi
        </h1>

        <p className="max-w-3xl text-sm leading-6 text-muted-foreground">
          Dağıtık para transferi platformunun operasyonel süreçlerine
          ve sistem mimarisine yönetici çalışma alanından erişin.
        </p>
      </section>

      <Card className="border-primary/20 bg-primary/[0.03] shadow-none">
        <CardContent className="flex flex-col gap-3 py-5 sm:flex-row sm:items-center">
          <div className="flex size-11 shrink-0 items-center justify-center rounded-xl bg-primary/10 text-primary">
            <ShieldAlert className="size-5" />
          </div>

          <div>
            <p className="text-sm font-semibold">
              Yönetici yetkisi
            </p>

            <p className="mt-1 text-xs leading-5 text-muted-foreground">
              Yönetici hesabı mutabakat, raporlama ve anomali
              inceleme ekranlarına erişebilir. Platform Gözlem ve
              Dayanıklılık Merkezi üzerinden servis sağlığını, Saga
              durumlarını, Outbox mesajlarını, Kafka tüketici
              gecikmelerini ve Redis durumunu takip edebilir.
            </p>
          </div>
        </CardContent>
      </Card>

      <section className="space-y-3">
        <div>
          <h2 className="text-base font-semibold">
            Platform Araçları
          </h2>

          <p className="mt-1 text-xs text-muted-foreground">
            Canlı sistem gözlemi ve kontrollü dayanıklılık deneylerine erişin.
          </p>
        </div>

        <div className="grid gap-4 xl:grid-cols-2 2xl:grid-cols-4">
          <AdminAccessCard
            title="Demo Merkezi"
            description="Canlı platform metriklerini inceleyin. Saga telafisi, Kafka kesintisi ve consumer lag senaryolarını kontrollü olarak çalıştırın."
            icon={PlayCircle}
            href="/platform/demo-center"
            actionLabel="Demo Merkezini Aç"
          />
        </div>
      </section>

      <section className="space-y-3">
        <div>
          <h2 className="text-base font-semibold">
            Operasyonel Kontrol
          </h2>

          <p className="mt-1 text-xs text-muted-foreground">
            Operasyon ekibiyle ortak kullanılan iş süreçlerine erişin.
          </p>
        </div>

        <div className="grid gap-4 xl:grid-cols-2 2xl:grid-cols-4">
          <AdminAccessCard
            title="Mutabakat Merkezi"
            description="Transfer kayıtlarını ve banka ledger hareketlerini karşılaştırın. Belirli bir iş günü için mutabakat çalışması başlatın ve sonuçlarını inceleyin."
            icon={Activity}
            href="/operations/reconciliation"
            actionLabel="Mutabakat Merkezini Aç"
          />

          <AdminAccessCard
            title="Anomali İzleme"
            description="Isolation Forest modeli tarafından skorlanan transferleri ve mutabakat sırasında tespit edilen anomalileri inceleyin."
            icon={ShieldAlert}
            href="/operations/anomalies"
            actionLabel="Anomali İzlemeyi Aç"
          />

          <AdminAccessCard
            title="Mutabakat Raporları"
            description="Günlük mutabakat metriklerini, tarih bazlı performansı ve geçmiş çalışma kayıtlarını inceleyin."
            icon={ClipboardList}
            href="/operations/reports"
            actionLabel="Raporları Görüntüle"
          />

          <AdminAccessCard
            title="Transfer İzleme"
            description="Transfer ID üzerinden dağıtık işlem yaşam döngüsünü, Saga adımlarını ve Outbox event kayıtlarını inceleyin."
            icon={Search}
            href="/operations/transfers/trace"
            actionLabel="Transferi İncele"
          />
        </div>
      </section>

      <section className="space-y-3">
        <div>
          <h2 className="text-base font-semibold">
            Platform Mimarisi
          </h2>

          <p className="mt-1 text-xs text-muted-foreground">
            Sistemin temel bileşenlerini ve aralarındaki sorumlulukları inceleyin.
          </p>
        </div>

        <div className="grid gap-4 xl:grid-cols-2">
          <ArchitectureCard
            title="Transfer ve Saga Yönetimi"
            description="Para transferinin merkezi orkestrasyon ve dağıtık işlem akışı."
            icon={Workflow}
            components={[
              "API Gateway: İstemci isteklerini yönlendirir ve güvenlik kontrollerini uygular.",
              "Transfer Service: Saga adımlarını ve transfer yaşam döngüsünü yönetir.",
              "Transfer DB: Transfer, Saga ve Outbox/Inbox kayıtlarını saklar.",
            ]}
          />

          <ArchitectureCard
            title="Event-Driven Banka İşlemleri"
            description="Banka servisleri arasındaki asenkron komut ve sonuç iletişimi."
            icon={GitBranch}
            components={[
              "Kafka: Banka işlem komutlarını ve sonuç olaylarını taşır.",
              "Payment Service A: Spring Boot tabanlı Bank A işlemlerini yürütür.",
              "Payment Service B: Quarkus tabanlı Bank B işlemlerini yürütür.",
              "Her banka kendi hesabını, ledger kayıtlarını ve Outbox/Inbox tablolarını yönetir.",
            ]}
          />

          <ArchitectureCard
            title="Mutabakat ve Anomali Analizi"
            description="Transfer kayıtlarının banka hareketleriyle karşılaştırılması."
            icon={Activity}
            components={[
              "Reconciliation Service: Transfer ve banka ledger verilerini HTTP üzerinden toplar.",
              "Kural motoru: Eksik kayıt, tutar uyuşmazlığı ve durum tutarsızlıklarını kontrol eder.",
              "ML Service: Isolation Forest ile anomali skoru üretir.",
              "T+1 çalışma: Önceki günün işlemleri için zamanlanmış mutabakat yürütülür.",
            ]}
          />

          <ArchitectureCard
            title="Altyapı ve Güvenlik"
            description="Uygulamanın kimlik doğrulama ve altyapı bileşenleri."
            icon={Network}
            components={[
              "Keycloak: Kullanıcı kimlik doğrulamasını ve rol yönetimini sağlar.",
              "Redis: API Gateway transfer istekleri için rate limiting uygular.",
              "PostgreSQL: Servislerin birbirinden bağımsız veritabanlarını barındırır.",
              "Docker Compose: Yerel geliştirme ortamındaki bileşenleri çalıştırır.",
            ]}
          />
        </div>
      </section>

      <Card className="shadow-none">
        <CardHeader>
          <CardTitle className="flex items-center gap-2 text-base">
            <Database className="size-5 text-primary" />
            Mimari sınırlar
          </CardTitle>

          <CardDescription>
            Dağıtık sistemde bileşenlerin birbirinden bağımsız sorumlulukları.
          </CardDescription>
        </CardHeader>

        <CardContent className="grid gap-3 sm:grid-cols-2">
          <div className="rounded-xl bg-muted/40 p-4">
            <p className="text-sm font-medium">
              Servis başına veritabanı
            </p>

            <p className="mt-1 text-xs leading-5 text-muted-foreground">
              Transfer ve banka servisleri kendi verilerini yönetir.
              Servisler arasında doğrudan veritabanı erişimi veya
              fiziksel foreign key ilişkisi bulunmaz.
            </p>
          </div>

          <div className="rounded-xl bg-muted/40 p-4">
            <p className="text-sm font-medium">
              İşlem akışı ve mutabakat ayrımı
            </p>

            <p className="mt-1 text-xs leading-5 text-muted-foreground">
              Kafka Saga iletişiminde kullanılır. T+1 mutabakat ise
              servislerden HTTP üzerinden veri toplar; Kafka akışının
              bir parçası değildir. Redis de Saga koordinasyonunda
              kullanılmaz.
            </p>
          </div>
        </CardContent>
      </Card>
    </div>
  )
}

