<div align="center">

[🇬🇧 English](#english) · [🇹🇷 Türkçe](#turkce) 

</div>

<a id="top"></a>

<div align="center">

# 🏦 Fault-Tolerant Distributed Money Transfer System

**Hata Toleranslı Dağıtık Para Transferi ve Otomatik Mutabakat Sistemi**

A distributed banking application demonstrating Saga orchestration, Kafka-based messaging, T+1 reconciliation, and ML-assisted anomaly detection.

[Architecture](#architecture) · [Database](#database-architecture) · [Performance](#performance-benchmark) · [Screenshots](#application-screenshots)

<br/>

![Java 21](https://img.shields.io/badge/Java-21-ED8B00?style=flat-square&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.x-6DB33F?style=flat-square&logo=spring&logoColor=white)
![Quarkus](https://img.shields.io/badge/Quarkus-3.x-4695EB?style=flat-square&logo=quarkus&logoColor=white)
![Python 3](https://img.shields.io/badge/Python-3-3776AB?style=for-the-badge&logo=python&logoColor=white)
![React](https://img.shields.io/badge/React-19-61DAFB?style=flat-square&logo=react&logoColor=black)
![TypeScript](https://img.shields.io/badge/TypeScript-6-3178C6?style=flat-square&logo=typescript&logoColor=white)
![Kafka](https://img.shields.io/badge/Apache_Kafka-4.x-231F20?style=flat-square&logo=apachekafka&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-4169E1?style=flat-square&logo=postgresql&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?style=flat-square&logo=docker&logoColor=white)

[Performance Report](https://htmlpreview.github.io/?https://github.com/ErayYalman/fault-tolerant-money-transfer/blob/main/docs/performance/benchmark-report.html)

</div>

---

<a id="english"></a>

## 🇬🇧 English

### Overview

This project is a locally runnable, containerized banking application that simulates money transfers between two independent bank services. It focuses on distributed transaction coordination, fault handling, reliable event processing, reconciliation, and operational visibility.

The Transfer Service coordinates a Saga across **Payment Service A (Spring Boot)** and **Payment Service B (Quarkus)**. Kafka carries asynchronous commands/events, while polling-based Transactional Outbox and Inbox/idempotency mechanisms handle at-least-once delivery. A separate reconciliation service compares transfer and ledger data through read-only service APIs and can request anomaly scores from an Isolation Forest model.

> This is an academic/demo system. It simulates banking workflows and is not connected to real payment networks or intended for production financial processing.

### What the application demonstrates

- **Distributed transfers:** A Saga orchestrator coordinates debit, credit, state transitions, and compensation.
- **Fault handling:** A failed Bank B credit can lead to a compensating reversal at Bank A.
- **Reliable messaging:** Polling Outbox, Inbox deduplication, idempotent consumers, and correlation-based Kafka message keys.
- **T+1 reconciliation:** Previous-calendar-day reconciliation using service APIs instead of cross-service database access.
- **Discrepancy detection:** `MISSING_CREDIT`, `AMOUNT_MISMATCH`, and `STATUS_MISMATCH` rules.
- **ML-assisted anomaly detection:** FastAPI and an Isolation Forest model score transaction behavior.
- **Security:** Keycloak OIDC/JWT authentication, role-based authorization, service-to-service client credentials, and Redis-backed API rate limiting.
- **Operations UI:** Role-specific customer/operations/admin screens, an admin-only Demo Center, platform topology, and observability views.
- **Monitoring:** Prometheus metrics and a provisioned Grafana dashboard.

### Application screenshots

| Customer workspace | Interbank transfer |
|---|---|
| ![Customer overview](docs/screenshots/01-customer-overview.png) | ![Interbank transfer](docs/screenshots/02-interbank-transfer.png) |
| *Customer overview and account summary* | *Transfer form with source and destination banks* |

| Transfer trace and Saga | Reconciliation pipeline |
|---|---|
| ![Transfer trace](docs/screenshots/03-transfer-trace-saga.png) | ![Reconciliation pipeline](docs/screenshots/04-reconciliation-pipeline.png) |
| *Transfer lifecycle and compensation path* | *T+1 reconciliation run and rule results* |

| Anomaly details | Admin Demo Center |
|---|---|
| ![Anomaly details](docs/screenshots/05-anomaly-details.png) | ![Admin Demo Center](docs/screenshots/06-admin-demo-center.png) |
| *Anomaly score and contributing transaction details* | *Controlled demo scenarios and platform tools* |

| Platform topology | Grafana observability |
|---|---|
| ![Platform topology](docs/screenshots/07-platform-topology.png) | ![Grafana dashboard](docs/screenshots/08-grafana-observability.png) |
| *Measured component health and topology* | *Prometheus-backed Grafana dashboard* |

---

<a id="architecture"></a>

## Architecture

### Service map

| Component | Technology | Responsibility |
|---|---|---|
| API Gateway | Spring Cloud Gateway (WebFlux) | Routes client requests, validates JWTs, applies Redis-backed rate limits |
| Transfer Service | Java 21, Spring Boot 3 | Saga orchestration, transfer lifecycle, Outbox/Inbox and trace API |
| Payment Service A | Java 21, Spring Boot 3 | Bank A accounts, debit/reversal operations, ledger, Outbox/Inbox |
| Payment Service B | Java 21, Quarkus 3, Hibernate ORM Panache | Bank B accounts, credit operations, ledger, Outbox/Inbox |
| Reconciliation Service | Java 21, Spring Boot 3 | T+1 runs, ledger comparison, discrepancy persistence, ML scoring integration |
| ML Service | Python, FastAPI, scikit-learn | Isolation Forest anomaly scoring |
| Frontend | React, TypeScript, Vite, Tailwind CSS | Customer, operations, and administration interfaces |
| Identity Provider | Keycloak | OIDC login, JWT issuance, realm roles, service clients |
| Event Broker | Apache Kafka (KRaft) | Asynchronous command and event transport |
| Databases | PostgreSQL 16 | Separate database ownership per backend service |
| Rate limiting | Redis | Gateway rate-limit state |
| Observability | Prometheus, Grafana, Kafka Exporter, Redis Exporter | Metrics collection and dashboards |

### Architecture diagrams

These diagrams are maintained in the repository under `docs/`.

| Core transfer architecture | Saga state machine |
|---|---|
| ![Core transfer architecture](docs/Bank-Transfer-Initiation.png) | ![Saga state machine](docs/Distributed-Transfer-Saga-State-Machine.png) |

| T+1 reconciliation flow | ML anomaly scoring pipeline |
|---|---|
| ![Reconciliation flow](docs/Nightly-Reconciliation-Engine-Flow-Architecture.png) | ![ML scoring pipeline](docs/ML-Anomaly-Scoring-Integration-Pipeline.png) |

### Transfer and messaging semantics

1. The Transfer Service creates and tracks a transfer using a correlation ID and idempotency key.
2. The Saga coordinates the Bank A debit and Bank B credit steps.
3. If the credit step fails after a successful debit, the orchestrator initiates the Bank A compensating reversal.
4. Transfer and payment services persist business changes and corresponding Outbox records in their own local database transactions.
5. Outbox relays publish pending messages to Kafka. A publish/status-update failure can cause duplicate delivery; consumers use Inbox/idempotency checks to avoid repeating the business operation.

The delivery model is **at-least-once with idempotent processing**. The project does not claim distributed exactly-once delivery or zero message loss.

Kafka message keys use the transfer correlation ID so related events are associated with the same partition key.

### T+1 reconciliation rules

The scheduled reconciliation job runs at **03:00 Europe/Istanbul** by default and selects the previous **calendar day**. The query window starts at local midnight (inclusive) and ends at the next local midnight (exclusive).

The current implementation does not skip weekends or public holidays and does not use a banking business-day calendar. Reconciliation reads transfer and ledger information through service APIs; it does not query another service's database directly.

Supported discrepancy rules:

- `MISSING_CREDIT`
- `AMOUNT_MISMATCH`
- `STATUS_MISMATCH`

### ML anomaly scoring

The reconciliation process can send transaction features to the FastAPI ML service. The current Isolation Forest feature set includes amount, transaction duration, debit/credit processing times, and recent transaction counts. Model training is an offline workflow; the training endpoint is disabled by default in the composed application.

### Security and roles

- The frontend uses Keycloak OIDC with Authorization Code Flow and PKCE.
- Backend APIs validate JWTs and apply role/authority checks.
- Customer ownership checks use the authenticated subject (`sub`) rather than trusting an account identifier supplied by the browser.
- Service-to-service calls use dedicated client-credentials clients and audience/authorized-party validation.
- The API Gateway applies Redis-backed rate limiting to transfer requests.
- The Demo Center is an administration feature; operations capabilities are separated from customer and admin workflows.

---

<a id="database-architecture"></a>

## Database architecture

The system follows **Database-per-Service**. Each backend service owns its database and schema. Cross-service identifiers such as `transfer_id` and `correlation_id` are logical references; there are no physical foreign keys between service databases. Foreign keys inside a service database are still used where appropriate.

| Database | Owner | Main tables | Initial migration |
|---|---|---|---|
| `transfer_db` | Transfer Service | `transfers`, `saga_state`, `outbox_events`, `inbox_messages` | [Transfer V1](backend/transfer-service/src/main/resources/db/migration/V1__create_transfer_tables.sql) · [Transfer Inbox V2](backend/transfer-service/src/main/resources/db/migration/V2__create_inbox_messages.sql) |
| `payment_a_db` | Payment Service A | `accounts`, `ledger_entries`, `inbox_messages`, `outbox_events` | [Payment A V1](backend/payment-service-a/src/main/resources/db/migration/V1__create_payment_a_tables.sql) |
| `payment_b_db` | Payment Service B | `accounts`, `ledger_entries`, `inbox_messages`, `outbox_events` | [Payment B V1](backend/payment-service-b/src/main/resources/db/migration/V1__create_payment_b_tables.sql) |
| `reconciliation_db` | Reconciliation Service | `reconciliation_runs`, `reconciliation_discrepancies`, `anomaly_scores` | [Reconciliation V1](backend/reconciliation-service/src/main/resources/db/migration/V1__create_reconciliation_tables.sql) |
| `keycloak` | Keycloak | Identity, realm, client, and role storage | Managed by Keycloak |

Database migrations are kept with the owning service under `src/main/resources/db/migration/` and are applied by the service's Flyway configuration.

### Logical ownership view

```mermaid
flowchart TB
  subgraph T[Transfer Service · transfer_db]
    TR[transfers]
    SS[saga_state]
    TO[outbox_events]
    TI[inbox_messages]
    TR --> SS
  end

  subgraph A[Payment Service A · payment_a_db]
    AA[accounts]
    AL[ledger_entries]
    AI[inbox_messages]
    AO[outbox_events]
    AA --> AL
  end

  subgraph B[Payment Service B · payment_b_db]
    BA[accounts]
    BL[ledger_entries]
    BI[inbox_messages]
    BO[outbox_events]
    BA --> BL
  end

  subgraph R[Reconciliation Service · reconciliation_db]
    RR[reconciliation_runs]
    RD[reconciliation_discrepancies]
    RA[anomaly_scores]
    RR --> RD
    RR --> RA
  end

  subgraph K[Identity · keycloak]
    KC[Keycloak-owned identity data]
  end

  TR -. "transfer_id / correlation_id · logical reference" .-> AL
  TR -. "transfer_id / correlation_id · logical reference" .-> BL
  TR -. "transfer_id / correlation_id · logical reference" .-> RR
```

The diagram shows ownership and selected relationships, not a shared relational schema. Dashed cross-service links represent identifiers used by APIs/events; they are not database foreign keys.

---

## Configuration and infrastructure references

| File | Purpose |
|---|---|
| [`example.env`](example.env) | Environment variable template for local Compose deployment |
| [`docker-compose.yml`](docker-compose.yml) | Main local platform definition |
| [`infra/keycloak/realm-export.json`](infra/keycloak/realm-export.json) | Imported Keycloak realm, clients, and roles |
| [`infra/prometheus/prometheus.yml`](infra/prometheus/prometheus.yml) | Prometheus scrape targets |
| [`infra/grafana/provisioning/dashboards/dashboard-provider.yml`](infra/grafana/provisioning/dashboards/dashboard-provider.yml) | Grafana dashboard provisioning |
| [`infra/grafana/dashboards/platform-observability.json`](infra/grafana/dashboards/platform-observability.json) | Platform observability dashboard definition |
| [`frontend/Dockerfile`](frontend/Dockerfile) | Multi-stage frontend build and Nginx runtime image |
| [`frontend/nginx.conf`](frontend/nginx.conf) | Frontend SPA fallback, `/api/` reverse proxy, and health endpoint |
| [`frontend/.env.example`](frontend/.env.example) | Optional frontend-only Vite development configuration |
| [`scripts/demo/set-bank-b-credit-consumer.ps1`](scripts/demo/set-bank-b-credit-consumer.ps1) | Local helper for enabling/disabling the Bank B credit consumer in a controlled demo |

---

## Run locally

### Prerequisites

- Docker Desktop with Docker Compose v2 or later
- Git

The full stack is built and started through Docker Compose. Separate local Java, Python, Node.js, or Kafka installations are not required for the standard Compose workflow.

### 1. Clone and configure

```powershell
git clone https://github.com/ErayYalman/fault-tolerant-money-transfer.git
cd fault-tolerant-money-transfer
Copy-Item example.env .env
```

Open `.env` and replace all placeholder or sample secrets with strong, unique local values. At minimum, review the PostgreSQL passwords, Keycloak admin password, service client secrets, Redis password, and Grafana admin password. Do not commit `.env`.

### 2. Validate and start

```powershell
docker compose config --quiet
docker compose up -d --build
docker compose ps
```

Wait for the containers with health checks to report `healthy` and for the application services to finish starting.

### 3. Open the services

| Component | Local URL |
|---|---|
| React application | [http://localhost:5173](http://localhost:5173) |
| Keycloak | [http://localhost:8180](http://localhost:8180) |
| API Gateway | [http://localhost:8084](http://localhost:8084) |
| Prometheus | [http://localhost:9090](http://localhost:9090) |
| Grafana | [http://localhost:3000](http://localhost:3000) |

Sign in through the application using a user configured in the imported `money-transfer` realm. The available pages depend on the user's assigned realm role. Grafana credentials are the values configured in `.env` (`GRAFANA_ADMIN_USER` and `GRAFANA_ADMIN_PASSWORD`).

The frontend is served by Nginx. Requests under `/api/` are proxied to the API Gateway, while the frontend uses Keycloak for OIDC authentication.

### 4. Stop the platform

```powershell
docker compose down
```

Named database and monitoring volumes are preserved. To delete the persisted local data as well, use `docker compose down -v` only when you intentionally want a clean local environment.

---

<a id="performance-benchmark"></a>

## Performance benchmark: Spring Boot vs Quarkus

A k6 benchmark compares the ledger-read endpoints of Payment Service A (Spring Boot) and Payment Service B (Quarkus). Requests are sent directly to the payment services; the API Gateway is not part of this endpoint comparison.

**[Open the interactive HTML performance report](https://htmlpreview.github.io/?https://github.com/ErayYalman/fault-tolerant-money-transfer/blob/main/docs/performance/benchmark-report.html)**

| 10 VU metric | Spring Boot · Payment A | Quarkus · Payment B |
|---|---:|---:|
| Ledger iterations / second (mean of 2 runs) | 739.20 | 1,219.38 |
| Mean response time (mean of 2 runs) | 13.37 ms | 8.03 ms |
| p95 (mean of the run-level p95 values) | 78.41 ms | 64.04 ms |
| p99 (mean of the run-level p99 values) | 82.32 ms | 68.87 ms |
| HTTP error rate | 0% | 0% |

The benchmark used `page=0`, `size=10`, a 60-second run at 10 VUs, and equal container limits: 1 CPU / 768 MiB for each payment service and 0.75 CPU / 512 MiB for each PostgreSQL container. The 10 VU figures above are arithmetic means of two separate runs; the percentile values are means of the two run-level percentile summaries, not percentiles recalculated from a merged raw sample set.

The two databases contained 23 and 11 ledger rows respectively at the time of measurement. The page size was set to 10 so each request returned up to the same number of rows, but the underlying full datasets and row contents were not identical. Results are therefore a project-specific endpoint comparison, not a universal Spring Boot-versus-Quarkus ranking. Stress, soak, write-path, startup-time, and full-Saga performance were not measured.

Archived 10 VU k6 summary files:

- [Payment A – run 1](scripts/performance/results/payment-a-10vu.json)
- [Payment A – run 2](scripts/performance/results/payment-a-10vu-r2.json)
- [Payment B – run 1](scripts/performance/results/payment-b-10vu.json)
- [Payment B – run 2](scripts/performance/results/payment-b-10vu-r2.json)

The k6 scenario is available at [`scripts/performance/k6/ledger-read.js`](scripts/performance/k6/ledger-read.js). Optional benchmark-only resource limits are defined in [`docker-compose.perf.yml`](docker-compose.perf.yml); they are not part of the default Compose stack.

---

## Repository layout

```text
.
├── backend/
│   ├── api-gateway/
│   ├── transfer-service/
│   ├── payment-service-a/
│   ├── payment-service-b/
│   ├── reconciliation-service/
│   └── ml-service/
├── frontend/
├── infra/
│   ├── grafana/
│   ├── keycloak/
│   └── prometheus/
├── docs/
│   ├── performance/
│   └── screenshots/         
├── scripts/
│   ├── demo/
│   └── performance/
├── docker-compose.yml
├── docker-compose.perf.yml
├── example.env
└── README.md
```

## Scope and implementation notes

- The messaging guarantee is at-least-once delivery with idempotent processing, not distributed exactly-once delivery.
- T+1 currently means the previous calendar day; weekends and holidays are not skipped.
- The ML model is an anomaly-scoring component and does not make or authorize payment decisions.
- The performance numbers apply to the measured ledger-read scenario and the recorded local Docker resource limits only.
- The repository is intended for academic demonstration and technical evaluation, not real-money transfers.

## License

This project is distributed under the [MIT License](LICENSE).

---

<a id="turkce"></a>

## 🇹🇷 Türkçe

### Proje hakkında

Bu proje, iki ayrı banka servisi arasında para transferini simüle eden, Docker Compose ile yerel ortamda çalıştırılabilen dağıtık bir bankacılık uygulamasıdır. Projenin odağında dağıtık işlem koordinasyonu, hata durumlarının yönetimi, güvenilir mesaj işleme, otomatik mutabakat ve operasyonel gözlemlenebilirlik bulunur.

Transfer Service, **Payment Service A (Spring Boot)** ve **Payment Service B (Quarkus)** servisleri arasındaki işlemi Saga yaklaşımıyla yönetir. Kafka, asenkron komut ve olayların taşınmasında kullanılır. Polling tabanlı Transactional Outbox ile Inbox/idempotency mekanizmaları at-least-once mesaj teslimini güvenli işleme yaklaşımıyla tamamlar. Ayrı bir mutabakat servisi, transfer ve ledger verilerini salt okunur servis API'leri üzerinden karşılaştırır ve gerektiğinde Isolation Forest modelinden anomali skoru alır.

> Bu proje akademik ve demo amaçlıdır. Gerçek ödeme ağlarına bağlı değildir ve gerçek para transferi veya üretim finansal işlemleri için tasarlanmamıştır.

### Öne çıkan özellikler

- **Dağıtık para transferi:** Saga orkestratörü debit, credit, durum geçişleri ve telafi adımlarını yönetir.
- **Hata toleransı:** Bank B kredi adımı başarısız olursa Bank A tarafında telafi/reversal işlemi başlatılabilir.
- **Güvenilir mesajlaşma:** Polling Outbox, Inbox deduplication, idempotent consumer ve correlation ID tabanlı Kafka mesaj anahtarı.
- **T+1 mutabakat:** Önceki takvim gününün servis API'leri üzerinden karşılaştırılması; başka servisin veritabanına doğrudan erişilmez.
- **Tutarsızlık tespiti:** `MISSING_CREDIT`, `AMOUNT_MISMATCH` ve `STATUS_MISMATCH` kuralları.
- **ML destekli anomali tespiti:** FastAPI ve Isolation Forest ile işlem davranışına anomali skoru üretilmesi.
- **Güvenlik:** Keycloak OIDC/JWT kimlik doğrulama, rol tabanlı yetkilendirme, servisler arası client credentials ve Redis tabanlı API rate limiting.
- **Operasyon arayüzü:** Müşteri, operasyon ve yönetici ekranları; yöneticiye özel Demo Merkezi, servis topolojisi ve gözlemlenebilirlik görünümleri.
- **Monitoring:** Prometheus metrikleri ve önceden yapılandırılmış Grafana dashboard'u.

### Uygulama ekran görüntüleri

| Müşteri ana sayfası | Bankalar arası transfer |
|---|---|
| ![Müşteri görünümü](docs/screenshots/01-customer-overview.png) | ![Bankalar arası transfer](docs/screenshots/02-interbank-transfer.png) |
| *Müşteri özeti ve hesaplar* | *Kaynak ve alıcı banka seçimiyle transfer ekranı* |

| Transfer takibi ve Saga | Mutabakat pipeline |
|---|---|
| ![Transfer takibi](docs/screenshots/03-transfer-trace-saga.png) | ![Mutabakat pipeline](docs/screenshots/04-reconciliation-pipeline.png) |
| *Transfer yaşam döngüsü ve compensation akışı* | *T+1 mutabakat çalışması ve kural sonuçları* |

| Anomali ayrıntısı | Yönetici Demo Merkezi |
|---|---|
| ![Anomali ayrıntısı](docs/screenshots/05-anomaly-details.png) | ![Demo Merkezi](docs/screenshots/06-admin-demo-center.png) |
| *Anomali skoru ve işlemi etkileyen ayrıntılar* | *Kontrollü demo senaryoları ve platform araçları* |

| Servis topolojisi | Grafana gözlemlenebilirlik |
|---|---|
| ![Servis topolojisi](docs/screenshots/07-platform-topology.png) | ![Grafana dashboard](docs/screenshots/08-grafana-observability.png) |
| *Ölçülen bileşenlerin durumu ve topoloji* | *Prometheus kaynaklı Grafana dashboard'u* |

---

## Sistem mimarisi

### Servisler ve sorumlulukları

| Bileşen | Teknoloji | Sorumluluk |
|---|---|---|
| API Gateway | Spring Cloud Gateway (WebFlux) | İstek yönlendirme, JWT kontrolü ve Redis tabanlı rate limiting |
| Transfer Service | Java 21, Spring Boot 3 | Saga orkestrasyonu, transfer yaşam döngüsü, Outbox/Inbox ve trace API |
| Payment Service A | Java 21, Spring Boot 3 | Bank A hesapları, debit/reversal işlemleri, ledger ve Outbox/Inbox |
| Payment Service B | Java 21, Quarkus 3, Hibernate ORM Panache | Bank B hesapları, credit işlemleri, ledger ve Outbox/Inbox |
| Reconciliation Service | Java 21, Spring Boot 3 | T+1 mutabakat, tutarsızlık kayıtları ve ML skorlama entegrasyonu |
| ML Service | Python, FastAPI, scikit-learn | Isolation Forest anomali skorlama |
| Frontend | React, TypeScript, Vite, Tailwind CSS | Müşteri, operasyon ve yönetici arayüzleri |
| Kimlik sağlayıcı | Keycloak | OIDC giriş, JWT, realm rolleri ve servis istemcileri |
| Mesaj aracısı | Apache Kafka (KRaft) | Asenkron komut ve olay iletimi |
| Veritabanları | PostgreSQL 16 | Backend servisleri için ayrı veritabanı sahipliği |
| Rate limiting | Redis | Gateway rate-limit durumu |
| Gözlemlenebilirlik | Prometheus, Grafana, Kafka Exporter, Redis Exporter | Metrik toplama ve dashboard'lar |

### Mimari çizimler

Aşağıdaki çizimler `docs/` klasöründe bulunur.

| Ana transfer mimarisi | Saga durum makinesi |
|---|---|
| ![Ana mimari](docs/Bank-Transfer-Initiation.png) | ![Saga durum makinesi](docs/Distributed-Transfer-Saga-State-Machine.png) |

| T+1 mutabakat akışı | ML anomali skorlama pipeline |
|---|---|
| ![Mutabakat akışı](docs/Nightly-Reconciliation-Engine-Flow-Architecture.png) | ![ML pipeline](docs/ML-Anomaly-Scoring-Integration-Pipeline.png) |

### Transfer ve mesajlaşma yaklaşımı

1. Transfer Service, correlation ID ve idempotency key ile transfer kaydını oluşturur ve takip eder.
2. Saga, Bank A debit ve Bank B credit adımlarını koordine eder.
3. Debit başarılı olduktan sonra credit başarısız olursa orkestratör Bank A tarafında telafi/reversal adımını başlatır.
4. Transfer ve ödeme servisleri iş verisini ve ilgili Outbox kaydını kendi yerel veritabanı transaction'larında saklar.
5. Outbox relay bekleyen mesajları Kafka'ya gönderir. Yayın başarılı olduktan sonra Outbox durum güncellemesi başarısız olursa mesaj tekrar teslim edilebilir; Inbox/idempotency kontrolleri iş işleminin yinelenmesini engeller.

Teslimat modeli **at-least-once ve idempotent işleme** yaklaşımındadır. Dağıtık exactly-once teslimat veya sıfır mesaj kaybı garantisi iddia edilmez.

Kafka mesaj anahtarı olarak transfer correlation ID değeri kullanılır; böylece aynı transfere ait olaylar aynı partition anahtarıyla ilişkilendirilir.

### T+1 mutabakat kuralları

Zamanlanmış mutabakat görevi varsayılan olarak her gün **03:00 Europe/Istanbul** saatinde çalışır ve bir önceki **takvim gününü** seçer. Sorgu aralığı yerel gece yarısından (dahil) bir sonraki gece yarısına (hariç) kadardır.

Mevcut uygulama hafta sonlarını veya resmi tatilleri atlamaz; banka iş günü takvimi kullanmaz. Mutabakat verileri servis API'leri üzerinden okur, başka bir servisin veritabanına doğrudan sorgu göndermez.

Desteklenen tutarsızlık kuralları:

- `MISSING_CREDIT`
- `AMOUNT_MISMATCH`
- `STATUS_MISMATCH`

### ML anomali skorlama

Mutabakat süreci, işlem özelliklerini FastAPI ML servisine göndererek anomali skoru alabilir. Mevcut Isolation Forest özellikleri tutarı, işlem süresini, debit/credit işleme sürelerini ve yakın dönem işlem sayılarını kapsar. Model eğitimi offline bir süreçtir; Compose ortamında eğitim endpoint'i varsayılan olarak kapalıdır.

### Güvenlik ve roller

- Frontend, Keycloak üzerinde OIDC Authorization Code Flow ve PKCE kullanır.
- Backend API'leri JWT doğrulaması ve rol/yetki kontrolleri uygular.
- Müşteri hesap sahipliği, tarayıcıdan gelen hesap kimliğine güvenmek yerine doğrulanmış token subject (`sub`) bilgisiyle denetlenir.
- Servisler arası çağrılarda ayrı client-credentials istemcileri ve audience/authorized-party doğrulamaları kullanılır.
- API Gateway, transfer isteklerinde Redis tabanlı rate limiting uygular.
- Demo Merkezi yönetici yetkisine sahip kullanıcılara ayrılmıştır; operasyon yetenekleri müşteri ve yönetici akışlarından ayrıdır.

---

## Veritabanı mimarisi

Sistem **Database-per-Service** yaklaşımını kullanır. Her backend servisi kendi veritabanının ve şemasının sahibidir. `transfer_id` ve `correlation_id` gibi servisler arası kimlikler mantıksal referanslardır; farklı servis veritabanları arasında fiziksel foreign key bulunmaz. Servis içindeki ilişkilerde gerektiğinde foreign key kullanılır.

| Veritabanı | Sahibi | Temel tablolar | Başlangıç migration dosyası |
|---|---|---|---|
| `transfer_db` | Transfer Service | `transfers`, `saga_state`, `outbox_events`, `inbox_messages` | [Transfer V1](backend/transfer-service/src/main/resources/db/migration/V1__create_transfer_tables.sql) · [Transfer Inbox V2](backend/transfer-service/src/main/resources/db/migration/V2__create_inbox_messages.sql) |
| `payment_a_db` | Payment Service A | `accounts`, `ledger_entries`, `inbox_messages`, `outbox_events` | [Payment A V1](backend/payment-service-a/src/main/resources/db/migration/V1__create_payment_a_tables.sql) |
| `payment_b_db` | Payment Service B | `accounts`, `ledger_entries`, `inbox_messages`, `outbox_events` | [Payment B V1](backend/payment-service-b/src/main/resources/db/migration/V1__create_payment_b_tables.sql) |
| `reconciliation_db` | Reconciliation Service | `reconciliation_runs`, `reconciliation_discrepancies`, `anomaly_scores` | [Reconciliation V1](backend/reconciliation-service/src/main/resources/db/migration/V1__create_reconciliation_tables.sql) |
| `keycloak` | Keycloak | Kimlik, realm, istemci ve rol verileri | Keycloak tarafından yönetilir |

Veritabanı migration dosyaları ilgili servisin `src/main/resources/db/migration/` klasöründe tutulur ve servisin Flyway yapılandırması tarafından uygulanır.

### Mantıksal veritabanı sahipliği

```mermaid
flowchart TB
  subgraph T[Transfer Service · transfer_db]
    TR[transfers]
    SS[saga_state]
    TO[outbox_events]
    TI[inbox_messages]
    TR --> SS
  end

  subgraph A[Payment Service A · payment_a_db]
    AA[accounts]
    AL[ledger_entries]
    AI[inbox_messages]
    AO[outbox_events]
    AA --> AL
  end

  subgraph B[Payment Service B · payment_b_db]
    BA[accounts]
    BL[ledger_entries]
    BI[inbox_messages]
    BO[outbox_events]
    BA --> BL
  end

  subgraph R[Reconciliation Service · reconciliation_db]
    RR[reconciliation_runs]
    RD[reconciliation_discrepancies]
    RA[anomaly_scores]
    RR --> RD
    RR --> RA
  end

  subgraph K[Identity · keycloak]
    KC[Keycloak kimlik verileri]
  end

  TR -. "transfer_id / correlation_id · mantıksal referans" .-> AL
  TR -. "transfer_id / correlation_id · mantıksal referans" .-> BL
  TR -. "transfer_id / correlation_id · mantıksal referans" .-> RR
```

Bu çizim servis sahipliğini ve seçilmiş ilişkileri gösterir; ortak bir ilişkisel şema değildir. Kesikli servisler arası bağlantılar API/olaylarda kullanılan kimlikleri belirtir, veritabanı foreign key'i değildir.

---

## Yapılandırma ve altyapı dosyaları

| Dosya | Açıklama |
|---|---|
| [`example.env`](example.env) | Yerel Compose ortamı için ortam değişkeni şablonu |
| [`docker-compose.yml`](docker-compose.yml) | Ana yerel platform tanımı |
| [`infra/keycloak/realm-export.json`](infra/keycloak/realm-export.json) | İçe aktarılan Keycloak realm, istemci ve roller |
| [`infra/prometheus/prometheus.yml`](infra/prometheus/prometheus.yml) | Prometheus scrape hedefleri |
| [`infra/grafana/provisioning/dashboards/dashboard-provider.yml`](infra/grafana/provisioning/dashboards/dashboard-provider.yml) | Grafana dashboard provisioning yapılandırması |
| [`infra/grafana/dashboards/platform-observability.json`](infra/grafana/dashboards/platform-observability.json) | Platform gözlemlenebilirlik dashboard tanımı |
| [`frontend/Dockerfile`](frontend/Dockerfile) | Multi-stage frontend build ve Nginx runtime imajı |
| [`frontend/nginx.conf`](frontend/nginx.conf) | SPA fallback, `/api/` reverse proxy ve health endpoint |
| [`frontend/.env.example`](frontend/.env.example) | İsteğe bağlı, yalnızca frontend Vite geliştirmesi için ortam ayarları |
| [`scripts/demo/set-bank-b-credit-consumer.ps1`](scripts/demo/set-bank-b-credit-consumer.ps1) | Kontrollü demo sırasında Bank B credit consumer açma/kapama yardımcı betiği |

---

## Yerel ortamda çalıştırma

### Gereksinimler

- Docker Desktop ve Docker Compose v2 veya üzeri
- Git

Standart Compose akışında tüm servisler Docker üzerinden derlenip başlatılır. Ayrıca yerel Java, Python, Node.js veya Kafka kurulumu gerekmez.

### 1. Projeyi klonla ve ortamı yapılandır

```powershell
git clone https://github.com/ErayYalman/fault-tolerant-money-transfer.git
cd fault-tolerant-money-transfer
Copy-Item example.env .env
```

`.env` dosyasını açıp örnek veya yer tutucu tüm secret değerlerini güçlü ve birbirinden farklı yerel değerlerle değiştir. Özellikle PostgreSQL parolalarını, Keycloak yönetici parolasını, servis istemci secret'larını, Redis parolasını ve Grafana yönetici parolasını kontrol et. `.env` dosyasını Git'e gönderme.

### 2. Yapılandırmayı doğrula ve platformu başlat

```powershell
docker compose config --quiet
docker compose up -d --build
docker compose ps
```

Health check tanımlı konteynerlerin `healthy` olmasını ve uygulama servislerinin başlangıç işlemlerini tamamlamasını bekle.

### 3. Uygulamayı aç

| Bileşen | Yerel adres |
|---|---|
| React uygulaması | [http://localhost:5173](http://localhost:5173) |
| Keycloak | [http://localhost:8180](http://localhost:8180) |
| API Gateway | [http://localhost:8084](http://localhost:8084) |
| Prometheus | [http://localhost:9090](http://localhost:9090) |
| Grafana | [http://localhost:3000](http://localhost:3000) |

Uygulamaya, içe aktarılan `money-transfer` realm'inde yapılandırılmış bir kullanıcıyla giriş yap. Görüntülenebilen sayfalar kullanıcının realm rolüne göre değişir. Grafana giriş bilgileri `.env` dosyasındaki `GRAFANA_ADMIN_USER` ve `GRAFANA_ADMIN_PASSWORD` değerleridir.

Frontend Nginx üzerinden sunulur. `/api/` altındaki istekler API Gateway'e proxy edilir; OIDC kimlik doğrulaması için Keycloak kullanılır.

### 4. Platformu durdur

```powershell
docker compose down
```

İsimlendirilmiş veritabanı ve monitoring volume'ları korunur. Kalıcı yerel verileri de silmek için yalnızca temiz bir ortama bilinçli olarak ihtiyaç duyduğunda `docker compose down -v` kullan.

---

## Performans karşılaştırması: Spring Boot ve Quarkus

k6 benchmark çalışması Payment Service A (Spring Boot) ve Payment Service B (Quarkus) ledger okuma endpoint'lerini karşılaştırır. İstekler doğrudan Payment servislerine gönderilir; bu endpoint karşılaştırmasında API Gateway ölçüm yoluna dahil değildir.

**[Etkileşimli HTML performans raporunu aç](https://htmlpreview.github.io/?https://github.com/ErayYalman/fault-tolerant-money-transfer/blob/main/docs/performance/benchmark-report.html)**

| 10 VU metriği | Spring Boot · Payment A | Quarkus · Payment B |
|---|---:|---:|
| Ledger iterasyonu / saniye (2 koşu ort.) | 739,20 | 1.219,38 |
| Ortalama yanıt süresi (2 koşu ort.) | 13,37 ms | 8,03 ms |
| p95 (koşu bazlı p95 değerlerinin ort.) | 78,41 ms | 64,04 ms |
| p99 (koşu bazlı p99 değerlerinin ort.) | 82,32 ms | 68,87 ms |
| HTTP hata oranı | %0 | %0 |

Benchmark sırasında `page=0`, `size=10`, 10 VU ve 60 saniyelik yük kullanıldı. İki Payment servisine 1 CPU / 768 MiB, kendi PostgreSQL konteynerlerine 0,75 CPU / 512 MiB kaynak sınırı verildi. Yukarıdaki 10 VU değerleri iki ayrı koşunun aritmetik ortalamasıdır; yüzdelik değerler iki koşunun p95/p99 özetlerinin ortalamasıdır, birleştirilmiş ham örneklerden yeniden hesaplanmış yüzdelikler değildir.

Ölçüm zamanında iki veritabanında sırasıyla 23 ve 11 ledger kaydı vardı. Her isteğin en fazla aynı sayıda satır döndürmesi için sayfa boyutu 10 olarak ayarlandı; ancak iki veritabanının toplam veri kümeleri ve kayıt içerikleri aynı değildi. Bu nedenle sonuçlar projeye özgü endpoint karşılaştırmasıdır; evrensel Spring Boot–Quarkus performans sıralaması değildir. Stres, soak, yazma işlemi, başlangıç süresi veya uçtan uca Saga performansı ölçülmedi.

Arşivlenen 10 VU k6 sonuç dosyaları:

- [Payment A – 1. koşu](scripts/performance/results/payment-a-10vu.json)
- [Payment A – 2. koşu](scripts/performance/results/payment-a-10vu-r2.json)
- [Payment B – 1. koşu](scripts/performance/results/payment-b-10vu.json)
- [Payment B – 2. koşu](scripts/performance/results/payment-b-10vu-r2.json)

k6 senaryosu [`scripts/performance/k6/ledger-read.js`](scripts/performance/k6/ledger-read.js) konumundadır. İsteğe bağlı benchmark kaynak sınırları [`docker-compose.perf.yml`](docker-compose.perf.yml) dosyasında tanımlıdır; varsayılan Compose ortamına dahil değildir.

---

## Depo yapısı

```text
.
├── backend/
│   ├── api-gateway/
│   ├── transfer-service/
│   ├── payment-service-a/
│   ├── payment-service-b/
│   ├── reconciliation-service/
│   └── ml-service/
├── frontend/
├── infra/
│   ├── grafana/
│   ├── keycloak/
│   └── prometheus/
├── docs/
│   ├── performance/
│   └── screenshots/      
├── scripts/
│   ├── demo/
│   └── performance/
├── docker-compose.yml
├── docker-compose.perf.yml
├── example.env
└── README.md
```

## Kapsam ve uygulama notları

- Mesajlaşma garantisi at-least-once teslimat ve idempotent işlemedir; distributed exactly-once değildir.
- T+1 mevcut uygulamada bir önceki takvim gününü ifade eder; hafta sonları ve resmi tatiller atlanmaz.
- ML modeli anomali skoru üretir; ödeme kararını vermez veya yetkilendirme yapmaz.
- Performans sonuçları yalnızca ölçülen ledger okuma senaryosu ve belirtilen yerel Docker kaynak sınırları için geçerlidir.
- Proje akademik gösterim ve teknik değerlendirme amacı taşır; gerçek para transferi için tasarlanmamıştır.

## Lisans

Proje [MIT Lisansı](LICENSE) altında dağıtılır.

---

<div align="center">

[⬆ Back to top](#top)

</div>
