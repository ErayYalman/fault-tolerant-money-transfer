import { useState } from "react"
import {
  AlertTriangle,
  ArrowRight,
  Check,
  Clipboard,
  Database,
  RefreshCw,
  Terminal,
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

interface CommandCardProps {
  title: string
  command: string
  description: string
  copied: boolean
  onCopy: (command: string) => void
}

function CommandCard({
  title,
  command,
  description,
  copied,
  onCopy,
}: CommandCardProps) {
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
          {copied ? "Kopyalandı" : "Komutu Kopyala"}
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

export function DemoKafkaOutageGuide() {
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

  const stopCommand = "docker compose stop kafka"
  const startCommand = "docker compose start kafka"

  return (
    <Card className="border-border/70 shadow-sm">
      <CardHeader className="border-b border-border/70 bg-muted/20">
        <CardTitle className="flex items-center gap-2 text-base">
          <Database className="size-5 text-primary" />
          Kafka Kesintisi ve Outbox Dayanıklılığı
        </CardTitle>

        <CardDescription>
          Kafka broker erişilemez olduğunda transfer komutlarının
          Outbox'ta beklemesini ve broker geri geldiğinde otomatik
          olarak yayınlanmasını gerçek altyapı üzerinde gözlemleyin.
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
              Bu senaryo gerçek Kafka container'ını durdurur. Yalnızca
              yerel demo ortamında ve başka işlem yürütülmediğinden
              emin olduğunda uygula. Tarayıcı Kafka veya Docker
              üzerinde kontrol işlemi gerçekleştirmez.
            </p>
          </div>
        </div>

        <div className="space-y-3">
          <div className="flex items-center gap-2">
            <Terminal className="size-4 text-primary" />
            <p className="text-sm font-semibold">
              Terminal komutları
            </p>
          </div>

          <p className="text-xs leading-5 text-muted-foreground">
            Komutları proje kök dizininde, docker-compose.yml
            dosyasının bulunduğu klasörde çalıştır.
          </p>

          <CommandCard
            title="1. Kafka broker'ı durdur"
            command={stopCommand}
            description="Kafka container'ını durdurur. Diğer servisler ve veritabanları çalışmaya devam eder."
            copied={copiedCommand === stopCommand}
            onCopy={copyCommand}
          />

          <CommandCard
            title="2. Kafka broker'ı yeniden başlat"
            command={startCommand}
            description="Aynı Kafka container'ını ve kalıcı kafka_data volume'unu kullanarak broker'ı tekrar çalıştırır."
            copied={copiedCommand === startCommand}
            onCopy={copyCommand}
          />

          {copyFailed && (
            <p
              role="status"
              className="text-xs text-muted-foreground"
            >
              Komut panoya kopyalanamadı. Komut metnini seçerek
              manuel kopyalayabilirsin.
            </p>
          )}
        </div>

        <div className="space-y-3">
          <p className="text-sm font-semibold">
            Demo akışı
          </p>

          <div className="grid gap-3 lg:grid-cols-2">
            <ObservationCard
              title="3. Kafka kapalıyken transfer oluştur"
              description="Müşteri hesabıyla gerçek bir BANK_A → BANK_B transferi başlat."
              items={[
                "Hedef Bank B hesabı geçerli ve aktif olmalı.",
                "Transfer isteği ve ilk debit-requested Outbox kaydı Transfer Service veritabanına yazılır.",
                "Kafka'ya yayın başarısız olduğundan Outbox kaydı PENDING kalır.",
                "Transfer DEBIT_REQUESTED durumunda bekler; Bank A hesabından para çekilmez.",
              ]}
            />

            <ObservationCard
              title="4. Kesintiyi gözlemle"
              description="Transfer ID'yi İşlem Geçmişi ekranından alarak Transfer İzleme ekranında sorgula."
              items={[
                "Transfer yaşam döngüsünün DEBIT_REQUESTED aşamasında kaldığını gör.",
                "Outbox event durumunun PENDING olduğunu doğrula.",
                "Platform Gözlem Merkezi'nde bekleyen Outbox ve en eski mesaj yaşını takip et.",
              ]}
            />

            <ObservationCard
              title="5. Kafka'yı geri getir"
              description="İkinci komutu terminalde çalıştır ve broker'ın sağlıklı hale gelmesini bekle."
              items={[
                "Kafka broker yeniden erişilebilir hale gelir.",
                "Outbox relay yayınlamayı yeniden dener.",
                "Debit komutu Kafka'ya yayınlanır ve Outbox kaydı PUBLISHED olur.",
              ]}
            />

            <ObservationCard
              title="6. Otomatik toparlanmayı doğrula"
              description="Transfer İzleme ekranını yenile ve akışın devamını gözlemle."
              items={[
                "Bank A debit işlemini tamamlar.",
                "Bank B credit işlemini tamamlar.",
                "Transfer durumu COMPLETED olur.",
                "İlgili Outbox kayıtlarının yayınlandığını doğrula.",
              ]}
            />
          </div>
        </div>

        <div className="flex flex-col gap-3 rounded-lg border border-border/70 bg-muted/20 p-3 sm:flex-row sm:items-center sm:justify-between">
          <div className="flex items-center gap-2 text-xs text-muted-foreground">
            <RefreshCw className="size-4" />
            Kurtarma sonrasında transfer izleme ve Outbox metriklerini yenile.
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

        <p className="text-[11px] leading-5 text-muted-foreground">
          Not: Bu senaryoda Kafka kesintisi Saga telafisi başlatmaz.
          Debit komutu henüz tüketilmediği için kaynak hesaba
          dokunulmaz. Sistem mesajı Outbox'ta tutar ve broker
          döndüğünde normal akışı sürdürür.
        </p>
      </CardContent>
    </Card>
  )
}
