import {
  Activity,
  FlaskConical,
  Network,
} from "lucide-react"

import { Card, CardContent } from "@/components/ui/card"

import { SystemTopologySection } from "@/features/dashboard/components/system-topology-section"
import { PlatformObservabilitySection } from "@/features/dashboard/components/platform-observability-section"
import { DemoFaultControlSection } from "@/features/dashboard/components/demo-fault-control-section"
import { DemoKafkaConsumerPauseGuide } from "@/features/dashboard/components/demo-kafka-consumer-pause-guide"
import { DemoKafkaOutageGuide } from "@/features/dashboard/components/demo-kafka-outage-guide"

function DemoSectionHeader({
  icon: Icon,
  title,
  description,
}: {
  icon: React.ComponentType<{ className?: string }>
  title: string
  description: string
}) {
  return (
    <div className="flex items-start gap-3">
      <div className="flex size-10 shrink-0 items-center justify-center rounded-xl bg-primary/10 text-primary">
        <Icon className="size-5" />
      </div>

      <div>
        <h2 className="text-base font-semibold">
          {title}
        </h2>

        <p className="mt-1 max-w-3xl text-xs leading-5 text-muted-foreground">
          {description}
        </p>
      </div>
    </div>
  )
}

export function DemoCenterPage() {
  return (
    <div className="space-y-8">
      <section className="space-y-2">
        <p className="text-xs font-semibold tracking-[0.16em] text-primary">
          PLATFORM LAB
        </p>

        <h1 className="text-2xl font-semibold tracking-tight sm:text-3xl">
          Demo Merkezi
        </h1>

        <p className="max-w-3xl text-sm leading-6 text-muted-foreground">
          Dağıtık para transferi platformunun sistem sağlığını,
          servisler arasındaki iletişimi ve hata toleransı
          mekanizmalarını tek merkezden inceleyin.
        </p>
      </section>

      <Card className="border-primary/20 bg-primary/[0.03] shadow-none">
        <CardContent className="flex items-start gap-3 py-4">
          <FlaskConical className="mt-0.5 size-5 shrink-0 text-primary" />

          <div>
            <p className="text-sm font-semibold">
              Kontrollü dağıtık sistem deneyleri
            </p>

            <p className="mt-1 text-xs leading-5 text-muted-foreground">
              Aşağıdaki senaryolar gerçek backend, Kafka, Outbox,
              Inbox ve Saga akışlarını kullanır. Hata senaryolarını
              yalnızca yerel demo ortamında çalıştırın.
            </p>
          </div>
        </CardContent>
      </Card>

      <section className="space-y-4">
        <DemoSectionHeader
          icon={Network}
          title="Canlı Sistem Topolojisi"
          description="Dağıtık sistem bileşenlerini, aralarındaki iletişim akışlarını ve ölçülebilen servis sağlıklarını inceleyin."
        />

        <SystemTopologySection />
      </section>

      <section className="space-y-4">
        <DemoSectionHeader
          icon={Network}
          title="Platform Gözlem Merkezi"
          description="Uygulama servislerinin Prometheus sağlık durumunu, Kafka broker ve consumer lag değerlerini, Outbox mesajlarını ve Redis metriklerini takip edin."
        />

        <PlatformObservabilitySection />
      </section>

      <section className="space-y-4">
        <DemoSectionHeader
          icon={FlaskConical}
          title="Dayanıklılık Senaryoları"
          description="Üç farklı hata senaryosunu kontrollü olarak başlatın veya yönetin ve sistemin gerçek toparlanma davranışını gözlemleyin."
        />

        <div className="space-y-5">
          <DemoFaultControlSection />

          <DemoKafkaOutageGuide />

          <DemoKafkaConsumerPauseGuide />
        </div>
      </section>

      <section className="space-y-3 border-t border-border/70 pt-6">
        <div className="flex items-center gap-2">
          <Activity className="size-4 text-muted-foreground" />

          <p className="text-xs font-medium text-muted-foreground">
            Gözlemleme verileri otomatik yenilenir. Hata senaryolarında
            transferin sonucunu Transfer İzleme ekranından inceleyebilirsiniz.
          </p>
        </div>
      </section>
    </div>
  )
}
