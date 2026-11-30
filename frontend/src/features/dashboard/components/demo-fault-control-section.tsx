import {
  AlertCircle,
  ArrowRight,
  CheckCircle2,
  CircleX,
  FlaskConical,
  RefreshCw,
  ShieldAlert,
  Workflow,
} from "lucide-react"
import { Link } from "react-router"

import {
  ApiAuthenticationError,
  ApiError,
  ApiNetworkError,
  ApiTimeoutError,
} from "@/lib/api/api-error"

import { useDemoFaultControls } from "@/features/dashboard/hooks/useDemoFaultControls"

import { Button } from "@/components/ui/button"
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card"
import { Skeleton } from "@/components/ui/skeleton"

function getErrorMessage(error: unknown): string {
  if (error instanceof ApiAuthenticationError) {
    return "Oturum doğrulanamadı. Yeniden giriş yaparak tekrar deneyin."
  }

  if (error instanceof ApiNetworkError) {
    return "Payment Service B veya API Gateway servisine ulaşılamadı."
  }

  if (error instanceof ApiTimeoutError) {
    return "Demo kontrol isteği zamanında yanıt vermedi."
  }

  if (error instanceof ApiError) {
    if (error.status === 401) {
      return "Oturumunuz doğrulanamadı."
    }

    if (error.status === 403) {
      return "Bu kontrol için ADMIN rolü gerekiyor."
    }

    if (error.status === 404) {
      return "Demo hata enjeksiyonu backend ortamında etkin değil."
    }

    if (error.status >= 500) {
      return "Demo kontrol servisi şu anda isteği işleyemiyor."
    }

    return error.detail ?? error.message
  }

  return "Demo kontrolü sırasında beklenmeyen bir hata oluştu."
}

function StepCard({
  number,
  title,
  description,
}: {
  number: string
  title: string
  description: string
}) {
  return (
    <div className="flex gap-3 rounded-lg border border-border/70 p-3">
      <div className="flex size-7 shrink-0 items-center justify-center rounded-full bg-primary/10 text-xs font-semibold text-primary">
        {number}
      </div>

      <div className="min-w-0">
        <p className="text-sm font-medium">{title}</p>
        <p className="mt-1 text-xs leading-5 text-muted-foreground">
          {description}
        </p>
      </div>
    </div>
  )
}

export function DemoFaultControlSection() {
  const {
    query,
    armMutation,
    disarmMutation,
    isMutating,
  } = useDemoFaultControls()

  const status = query.data
  const armed = status?.bankBCreditFailureArmed === true
  const enabled = status?.enabled === true

  const actionError =
    armMutation.error ?? disarmMutation.error

  if (query.isPending && !status) {
    return (
      <section className="space-y-3">
        <div className="space-y-2">
          <Skeleton className="h-6 w-48" />
          <Skeleton className="h-4 w-96 max-w-full" />
        </div>

        <Skeleton className="h-64" />
      </section>
    )
  }

  if (query.isError && !status) {
    return (
      <section className="space-y-3">
        <div>
          <h2 className="text-base font-semibold">
            Demo Senaryoları
          </h2>
          <p className="mt-1 text-xs text-muted-foreground">
            Kontrollü hata senaryolarını yönetin.
          </p>
        </div>

        <Card className="border-destructive/30 shadow-none">
          <CardContent className="flex flex-col gap-3 py-5 sm:flex-row sm:items-center sm:justify-between">
            <div className="flex items-start gap-3">
              <AlertCircle className="mt-0.5 size-5 shrink-0 text-destructive" />

              <div>
                <p className="text-sm font-semibold">
                  Demo kontrol durumu alınamadı
                </p>
                <p className="mt-1 text-xs text-muted-foreground">
                  {getErrorMessage(query.error)}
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

  if (!status) {
    return null
  }

  const statusTitle = !enabled
    ? "Demo modu kapalı"
    : armed
      ? "Bir sonraki Bank B kredisi için hata kuruldu"
      : "Demo modu etkin — hata kurulu değil"

  const statusDescription = !enabled
    ? "APP_DEMO_FAULTS_ENABLED ortam değişkeni true olarak ayarlanmalı."
    : armed
      ? "Bank B'ye ulaşan bir sonraki kredi komutu kontrollü olarak başarısız olacak."
      : "Demo senaryosunu başlatmak için tek seferlik hata anahtarını kurabilirsiniz."

  const statusClass = !enabled
    ? "border-border bg-muted/40"
    : armed
      ? "border-amber-500/30 bg-amber-500/5"
      : "border-primary/20 bg-primary/[0.04]"

  return (
    <section className="space-y-3">
      <div>
        <p className="text-xs font-semibold tracking-[0.16em] text-primary">
          CONTROLLED FAILURE DEMO
        </p>

        <h2 className="mt-1 text-base font-semibold">
          Demo Senaryoları
        </h2>

        <p className="mt-1 max-w-3xl text-xs leading-5 text-muted-foreground">
          Dağıtık işlem mimarisinin hata toleransını gerçek Kafka,
          Outbox ve Saga akışı üzerinden gösterin.
        </p>
      </div>

      <Card className="border-border/70 shadow-sm">
        <CardHeader className="border-b border-border/70 bg-muted/20">
          <CardTitle className="flex items-center gap-2 text-base">
            <FlaskConical className="size-5 text-primary" />
            Bank B Kredi Hatası ve Otomatik Telafi
          </CardTitle>

          <CardDescription>
            Bir sonraki Bank B kredi komutunu kontrollü olarak
            başarısız kılar ve Saga'nın Bank A telafi adımını
            çalıştırmasını sağlar.
          </CardDescription>
        </CardHeader>

        <CardContent className="space-y-5">
          <div
            role="status"
            aria-live="polite"
            className={`flex flex-col gap-3 rounded-xl border p-4 sm:flex-row sm:items-center sm:justify-between ${statusClass}`}
          >
            <div className="flex items-start gap-3">
              {!enabled ? (
                <CircleX className="mt-0.5 size-5 shrink-0 text-muted-foreground" />
              ) : armed ? (
                <ShieldAlert className="mt-0.5 size-5 shrink-0 text-amber-600" />
              ) : (
                <CheckCircle2 className="mt-0.5 size-5 shrink-0 text-primary" />
              )}

              <div>
                <p className="text-sm font-semibold">
                  {statusTitle}
                </p>

                <p className="mt-1 text-xs leading-5 text-muted-foreground">
                  {statusDescription}
                </p>
              </div>
            </div>

            <div className="flex shrink-0 flex-wrap gap-2">
              <Button
                size="sm"
                onClick={() => armMutation.mutate()}
                disabled={
                  !enabled ||
                  armed ||
                  isMutating ||
                  query.isFetching
                }
              >
                {armMutation.isPending ? (
                  <RefreshCw className="size-4 animate-spin" />
                ) : (
                  <ShieldAlert className="size-4" />
                )}
                Hata Enjeksiyonunu Kur
              </Button>

              <Button
                size="sm"
                variant="outline"
                onClick={() => disarmMutation.mutate()}
                disabled={
                  !enabled ||
                  !armed ||
                  isMutating ||
                  query.isFetching
                }
              >
                Vazgeç
              </Button>

              <Button
                size="sm"
                variant="outline"
                onClick={() => void query.refetch()}
                disabled={query.isFetching || isMutating}
              >
                <RefreshCw
                  className={`size-4 ${query.isFetching ? "animate-spin" : ""}`}
                />
                Yenile
              </Button>
            </div>
          </div>

          {actionError && (
            <div
              role="alert"
              className="rounded-lg border border-destructive/30 bg-destructive/5 p-3 text-xs text-destructive"
            >
              {getErrorMessage(actionError)}
            </div>
          )}

          {query.isRefetchError && (
            <div
              role="status"
              className="rounded-lg border border-amber-500/30 bg-amber-500/5 p-3 text-xs text-muted-foreground"
            >
              Son durum yenilemesi başarısız oldu. Son başarılı
              sorgunun verileri gösteriliyor.
            </div>
          )}

          <div className="grid gap-3 lg:grid-cols-3">
            <StepCard
              number="1"
              title="Hata anahtarını kur"
              description="Yukarıdaki kontrolle bir sonraki Bank B kredi komutunu tek seferlik başarısız olacak şekilde hazırla."
            />

            <StepCard
              number="2"
              title="Bankalar arası transfer başlat"
              description="Müşteri hesabıyla BANK_A kaynak ve BANK_B hedef olacak şekilde normal bir transfer oluştur."
            />

            <StepCard
              number="3"
              title="Saga telafisini izle"
              description="Transfer İzleme ekranında CREDIT_FAILED, COMPENSATING ve COMPENSATED adımlarını incele."
            />
          </div>

          <div className="flex flex-col gap-3 rounded-lg border border-amber-500/20 bg-amber-500/[0.04] p-3 sm:flex-row sm:items-start">
            <AlertCircle className="mt-0.5 size-4 shrink-0 text-amber-600" />

            <div className="space-y-1">
              <p className="text-xs font-semibold">
                Demo kullanımı hakkında
              </p>

              <p className="text-xs leading-5 text-muted-foreground">
                Bu anahtar yalnızca bir sonraki Bank B kredi komutunu
                etkiler; tek kullanımdan sonra otomatik kapanır.
                Demo sırasında başka Bank B kredi işlemleri
                başlatılmamasına dikkat edin. Gerçek servis
                kesintisi oluşturmaz.
              </p>
            </div>
          </div>

          <div className="flex flex-wrap items-center justify-between gap-3 border-t border-border/70 pt-4">
            <div className="flex items-center gap-2 text-xs text-muted-foreground">
              <Workflow className="size-4" />
              Gerçek Saga ve Outbox olayları kullanılır.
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
    </section>
  )
}
