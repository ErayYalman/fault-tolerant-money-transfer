import { useState } from "react"
import {
  AlertTriangle,
  ArrowRight,
  Check,
  Clipboard,
  Clock,
  Database,
  Terminal,
  Workflow,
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

function CommandCard({
  title,
  command,
  description,
  copied,
  onCopy,
}: {
  title: string
  command: string
  description: string
  copied: boolean
  onCopy: (command: string) => void
}) {
  return (
    <div className="space-y-3 rounded-lg border border-border/70 p-4">
      <div>
        <p className="text-sm font-semibold">{title}</p>
        <p className="mt-1 text-xs leading-5 text-muted-foreground">
          {description}
        </p>
      </div>

      <div className="flex flex-col gap-2 rounded-lg bg-muted/60 p-3 sm:flex-row sm:items-center sm:justify-between">
        <code className="break-all text-xs font-medium">
          {command}
        </code>

        <Button
          size="sm"
          variant="outline"
          className="shrink-0"
          onClick={() => onCopy(command)}
        >
          {copied ? (
            <Check className="size-4" />
          ) : (
            <Clipboard className="size-4" />
          )}
          {copied ? "Kopyalandı" : "Kopyala"}
        </Button>
      </div>
    </div>
  )
}

function ObservationCard({
  title,
  description,
  items,
}: {
  title: string
  description: string
  items: string[]
}) {
  return (
    <div className="rounded-lg border border-border/70 p-4">
      <p className="text-sm font-semibold">{title}</p>

      <p className="mt-1 text-xs leading-5 text-muted-foreground">
        {description}
      </p>

      <ul className="mt-3 space-y-2">
        {items.map((item) => (
          <li
            key={item}
            className="flex items-start gap-2 text-xs leading-5 text-muted-foreground"
          >
            <span className="mt-1.5 size-1.5 shrink-0 rounded-full bg-primary/70" />
            {item}
          </li>
        ))}
      </ul>
    </div>
  )
}

export function DemoKafkaConsumerPauseGuide() {
  const [copiedCommand, setCopiedCommand] = useState<string | null>(null)
  const [copyFailed, setCopyFailed] = useState(false)

  async function copyCommand(command: string) {
    try {
      if (!navigator.clipboard?.writeText) {
        throw new Error("Clipboard API is unavailable")
      }

      await navigator.clipboard.writeText(command)

      setCopiedCommand(command)
      setCopyFailed(false)
    } catch {
      setCopiedCommand(null)
      setCopyFailed(true)
    }
  }

  const pauseCommand =
    "powershell -NoProfile -ExecutionPolicy Bypass -File .\\scripts\\demo\\set-bank-b-credit-consumer.ps1 -Enabled false"

  const resumeCommand =
    "powershell -NoProfile -ExecutionPolicy Bypass -File .\\scripts\\demo\\set-bank-b-credit-consumer.ps1 -Enabled true"

  const inspectCommand =
    "docker exec kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server kafka:19092 --describe --group payment-service-b"

  return (
    <Card className="border-border/70 shadow-sm">
      <CardHeader className="border-b border-border/70 bg-muted/20">
        <CardTitle className="flex items-center gap-2 text-base">
          <Clock className="size-5 text-primary" />
          Bank B Consumer Kesintisi ve Kafka Lag
        </CardTitle>

        <CardDescription>
          Bank B kredi tüketicisini geçici olarak devre dışı bırakın.
          Kafka mesajlarının tüketilmeden beklemesini ve consumer
          yeniden başladığında otomatik işlenmesini gözlemleyin.
        </CardDescription>
      </CardHeader>

      <CardContent className="space-y-5">
        <div className="flex items-start gap-3 rounded-lg border border-amber-500/30 bg-amber-500/[0.05] p-3">
          <AlertTriangle className="mt-0.5 size-4 shrink-0 text-amber-600" />

          <div className="space-y-1">
            <p className="text-xs font-semibold">
              Kontrollü yerel demo
            </p>

            <p className="text-xs leading-5 text-muted-foreground">
              Bu senaryo Payment Service B uygulamasını yeniden
              oluşturur ancak servisin tamamını durdurmaz. Yalnızca
              credit-requested Kafka tüketicisi devre dışı kalır.
              Demo sırasında başka BANK_A → BANK_B transferleri
              başlatılmamalıdır.
            </p>
          </div>
        </div>

        <div className="space-y-3">
          <div className="flex items-center gap-2">
            <Terminal className="size-4 text-primary" />
            <p className="text-sm font-semibold">
              Terminal ve ortam ayarları
            </p>
          </div>

          <p className="text-xs leading-5 text-muted-foreground">
            Komutları proje kök dizininde çalıştır. İlk komut
            mevcut .env dosyasını değiştirmez; yalnızca ilgili
            komut çalışırken ortam değişkenini geçici olarak
            override eder.
          </p>

          <CommandCard
            title="1. Bank B kredi tüketicisini kapat"
            command={pauseCommand}
            description="Script Payment B'yi consumer kapalı olarak yeniden oluşturur. .env dosyasını değiştirmen gerekmez."
            copied={copiedCommand === pauseCommand}
            onCopy={copyCommand}
          />

          <CommandCard
            title="2. Consumer lag değerini kontrol et"
            command={inspectCommand}
            description="Kafka consumer grubunun bekleyen mesajlarını gösterir."
            copied={copiedCommand === inspectCommand}
            onCopy={copyCommand}
          />

          <CommandCard
            title="3. Bank B kredi tüketicisini tekrar aç"
            command={resumeCommand}
            description="Script Payment B'yi consumer açık olarak yeniden oluşturur ve bekleyen mesajların işlenmesini sağlar."
            copied={copiedCommand === resumeCommand}
            onCopy={copyCommand}
          />

          {copyFailed && (
            <p
              role="status"
              className="text-xs text-muted-foreground"
            >
              Komut panoya kopyalanamadı. Metni seçerek manuel
              kopyalayabilirsin.
            </p>
          )}
        </div>

        <div className="space-y-3">
          <p className="text-sm font-semibold">
            Demo akışı
          </p>

          <div className="grid gap-3 lg:grid-cols-2">
            <ObservationCard
              title="5. Tüketiciyi kapat"
              description="Admin ekranından ilk komutu kopyala ve proje kök dizininde çalıştır."
              items={[
                "Payment Service B'nin çalıştığını doğrula.",
                "Daha önce başarılı bir Bank A → Bank B transferi yapılmış olmalı.",
                "Platform Gözlem Merkezi'nde payment-service-b consumer lag değerinin sıfıra yakın olduğunu kontrol et.",
                "Önceki demodan kalmış bekleyen kredi komutu bulunmamalı.",
              ]}
            />

            <ObservationCard
              title="6. Bankalar arası transfer oluştur"
              description="Müşteri hesabıyla gerçek bir BANK_A → BANK_B transferi başlat."
              items={[
                "Bank A kaynak hesabından para çekilir.",
                "Transfer Service kredi komutunu Kafka'ya yayınlar.",
                "Transfer CREDIT_REQUESTED durumunda bekler.",
                "Bank B henüz kredi işlemi yapmaz.",
              ]}
            />

            <ObservationCard
              title="7. Consumer lag birikimini izle"
              description="Platform Gözlem Merkezi'ndeki Kafka Consumer Group Lag alanını incele."
              items={[
                "payment-service-b grubunun lag değeri artar.",
                "Kafka mesajı saklamaya devam eder.",
                "Transfer Trace ekranında Saga CREDIT adımında görünür.",
                "Credit komutunun Outbox durumu PUBLISHED olmalıdır.",
              ]}
            />

            <ObservationCard
              title="8. Tüketiciyi geri getir"
              description="Admin ekranından üçüncü komutu kopyala ve çalıştır."
              items={[
                "credit-requested kanalı tekrar Kafka grubuna katılır.",
                "Consumer bekleyen mesajı tüketir.",
                "Bank B hesabına kredi ve ledger kaydı yazılır.",
                "credit-completed olayı Transfer Service'e ulaşır.",
              ]}
            />

            <ObservationCard
              title="9. Otomatik toparlanmayı doğrula"
              description="Transfer Trace ve Platform Gözlem ekranlarını yenile."
              items={[
                "Transfer COMPLETED durumuna geçer.",
                "Saga FINISHED adımına ulaşır.",
                "Kafka consumer lag yeniden sıfıra iner.",
                "Bank A ve Bank B bakiyeleri işlem tutarı kadar güncellenmiş olmalıdır.",
              ]}
            />
          </div>
        </div>

        <div className="flex items-start gap-3 rounded-lg border border-border/70 bg-muted/20 p-3">
          <Workflow className="mt-0.5 size-4 shrink-0 text-primary" />

          <div>
            <p className="text-xs font-semibold">
              Bu senaryonun önemli farkı
            </p>

            <p className="mt-1 text-xs leading-5 text-muted-foreground">
              Kafka'ya yayın başarılı olduğu için Transfer Service
              Outbox kaydı PUBLISHED durumundadır. Sorun yayınlama
              değil, tüketim tarafındadır. Bank A borçlandırması
              tamamlanmıştır; Bank B kredisi beklemektedir.
              Consumer tekrar başladığında yeni transfer oluşturmadan
              aynı mesaj işlenir. Bu durum otomatik telafi değildir.
            </p>
          </div>
        </div>

        <div className="flex flex-wrap items-center justify-between gap-3 border-t border-border/70 pt-4">
          <div className="flex items-center gap-2 text-xs text-muted-foreground">
            <Database className="size-4" />
            Kafka mesajı ve consumer offset'i üzerinden izlenir.
          </div>

          <Button
            size="sm"
            variant="outline"
            render={<Link to="/operations/transfers/trace" />}
          >
            Transfer İzlemeye Git
            <ArrowRight className="size-4" />
          </Button>
        </div>
      </CardContent>
    </Card>
  )
}
