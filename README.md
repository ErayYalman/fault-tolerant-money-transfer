<a id="top-en"></a>
<div align="center">

**🇬🇧 [English](#top-en) &nbsp;|&nbsp; 🇹🇷 [Türkçe](#top-tr)**

</div>

# 🏦 Fault-Tolerant Distributed Money Transfer System

> A distributed financial transaction prototype featuring Saga orchestration, transactional outbox over Kafka, T+1 automated reconciliation, and unsupervised ML anomaly detection.

<div align="center">

![Java 21](https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring Boot 3](https://img.shields.io/badge/Spring_Boot-3.x-6DB33F?style=for-the-badge&logo=spring&logoColor=white)
![Quarkus](https://img.shields.io/badge/Quarkus-3.x-4695EB?style=for-the-badge&logo=quarkus&logoColor=white)
![Apache Kafka](https://img.shields.io/badge/Apache_Kafka-Event_Streaming-231F20?style=for-the-badge&logo=apachekafka&logoColor=white)
![PostgreSQL 16](https://img.shields.io/badge/PostgreSQL-16-4169E1?style=for-the-badge&logo=postgresql&logoColor=white)
<br/>
![Python 3](https://img.shields.io/badge/Python-3-3776AB?style=for-the-badge&logo=python&logoColor=white)
![FastAPI](https://img.shields.io/badge/FastAPI-009688?style=for-the-badge&logo=fastapi&logoColor=white)
![scikit-learn](https://img.shields.io/badge/scikit_learn-F7931E?style=for-the-badge&logo=scikit-learn&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?style=for-the-badge&logo=docker&logoColor=white)

[Features](#features) · [Technology Stack](#️-technology-stack) · [Interactive Prototype](#-interactive-prototype) · [Architecture](#system-architecture) ·
 [Database](#database) · [License](#license)

</div>

---

## 📖 About the Project
This project simulates a secure, fault-tolerant money transfer process between two distinct banking microservices. It implements the **Saga Pattern (Orchestration)** and **Transactional Outbox Pattern** over **Apache Kafka** to handle distributed transactions safely. Additionally, it introduces a **T+1 Automated Reconciliation Engine** integrated with an **Unsupervised Machine Learning (Isolation Forest)** layer to detect behavioral anomalies.

## ✨ Features

* **Distributed Transaction Management:** Centralized Saga Orchestrator manages multi-step transfers and compensating transactions (reversals).
* **At-Least-Once Messaging:** Polling-based Transactional Outbox with idempotent consumers and Inbox deduplication. Duplicate delivery is possible and handled at the consumer level.
* **T+1 Reconciliation:** Daily reconciliation of the previous calendar day using read-only service APIs, without direct cross-service database access.
* **Behavioral Anomaly Detection:** FastAPI-based Isolation Forest scoring integrated into the reconciliation process.
* **Security:** Keycloak-based OIDC authentication, role-based authorization, service-to-service client credentials and Redis-backed rate limiting.
* **Operations and Observability:** Admin-only Demo Center, controlled fault scenarios, Prometheus metrics and Grafana dashboards.
* **Frontend:** React and TypeScript application served through a multi-stage Docker build and Nginx.

## 🛠️ Technology Stack

* **Backend:** Java 21, Spring Boot 3, Quarkus 3
* **Frontend:** React, TypeScript, Vite, Tailwind CSS
* **Messaging:** Apache Kafka
* **Database:** PostgreSQL 16, database-per-service
* **Security:** Keycloak, OAuth2/OIDC, JWT
* **Machine Learning:** Python, FastAPI, scikit-learn, Isolation Forest
* **Observability:** Prometheus, Grafana, Kafka Exporter, Redis Exporter
* **Infrastructure:** Docker, Docker Compose, Nginx, Redis

## 📅 T+1 Reconciliation Semantics

The scheduled reconciliation job runs every day at **03:00 Europe/Istanbul** by default.

For each execution, the service selects the previous **calendar day**:

`businessDate = LocalDate.now(zoneId).minusDays(1)`

The reconciliation period covers the selected date from local midnight (inclusive) to the next local midnight (exclusive).

This implementation uses calendar-day semantics. It does not currently skip weekends or public holidays and does not implement a banking business-day calendar.

The schedule and time zone are configurable through:

* `RECONCILIATION_SCHEDULE_ENABLED`
* `RECONCILIATION_SCHEDULE_CRON`
* `RECONCILIATION_TIME_ZONE`

Manual reconciliation can also be triggered through the authorized API.

## 🔄 Messaging and Delivery Semantics

The services use polling-based Transactional Outbox and idempotent message consumers.

* Business state changes and corresponding Outbox records are persisted in the same local database transaction.
* Outbox relays publish pending messages to Kafka.
* A message may be delivered more than once if publishing succeeds but the Outbox status update fails.
* Consumers use Inbox/idempotency mechanisms to prevent duplicate business processing.
* Kafka message keys use the transfer correlation ID to keep related events associated with the same partition.

The messaging model is **at-least-once delivery with idempotent processing**. The system does not claim distributed exactly-once delivery.

## 🚀 Running Locally

### Prerequisites

* Docker Desktop with Docker Compose
* Git

### 1. Configure environment

Copy the example environment file:

Windows PowerShell:

```powershell
Copy-Item example.env .env
```

Linux/macOS:

```bash
cp example.env .env
```

Update the placeholder credentials in .env. Use strong, unique values for database passwords, Keycloak credentials and the Redis password.

### 2. Validate and start the platform

```bash
docker compose config --quiet
docker compose up -d --build
```

Check container status:

```bash
docker compose ps
```

### 3. Open the application

Component	URL
React Frontend	http://localhost:5173
Keycloak	http://localhost:8180
API Gateway	http://localhost:8084
Prometheus	http://localhost:9090
Grafana	http://localhost:3000

The application uses Keycloak for authentication. Access to application pages and administrative features depends on the assigned role.

### 4. Stop the platform

```bash
docker compose down
```

Named database and monitoring volumes are preserved.

To remove the volumes as well, use `docker compose down -v`. This deletes persisted local data.

## 📊 Performance Benchmark Report

A detailed performance benchmark report is available:

[Performance Benchmark Report](docs/performance/benchmark-report.html)

## 🚀 Interactive Prototype

The complete interactive prototype is available as a live GitHub Pages site.

<p align="center"> <a href="https://erayyalman.github.io/fault-tolerant-money-transfer/"> <strong>→ Open the Live Interactive Prototype ←</strong> </a> </p>


<a id="system-architecture"></a>
## 🏗️ System Architecture

| 🏛️ Core Architecture | 🔄 Saga State Machine |
|---|---|
| <img src="docs/Bank-Transfer-Initiation.png" width="450"/> | <img src="docs/Distributed-Transfer-Saga-State-Machine.png" width="450"/> |

| 🕵️ T+1 Reconciliation Flow | 🧠 ML Anomaly Pipeline |
|---|---|
| <img src="docs/Nightly-Reconciliation-Engine-Flow-Architecture.png" width="450"/> | <img src="docs/ML-Anomaly-Scoring-Integration-Pipeline.png" width="450"/> |

<a id="database"></a>
## 🗄️ Database Architecture

Each service owns and manages its own database (**Database-per-Service**).

1. `transfer_db` — Transfer Service
2. `payment_a_db` — Payment Service A
3. `payment_b_db` — Payment Service B
4. `reconciliation_db` — Reconciliation Service
5. `keycloak` — Keycloak identity storage

<a id="license"></a>
## 📄 License

MIT License

Copyright (c) 2026 Eray Yalman

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.

---

<a id="top-tr"></a>
<div align="center">

**🇬🇧 [English](#top-en) &nbsp;|&nbsp; 🇹🇷 [Türkçe](#top-tr)**

</div>

# 🏦 Hata Toleranslı Dağıtık Para Transfer Sistemi

> Saga orkestrasyonu, Kafka üzerinden Outbox deseni, T+1 otomatik mutabakat ve gözetimsiz (unsupervised) ML anomali tespiti içeren dağıtık finansal işlem prototipi.

<div align="center">

![Java 21](https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring Boot 3](https://img.shields.io/badge/Spring_Boot-3.x-6DB33F?style=for-the-badge&logo=spring&logoColor=white)
![Quarkus](https://img.shields.io/badge/Quarkus-3.x-4695EB?style=for-the-badge&logo=quarkus&logoColor=white)
![Apache Kafka](https://img.shields.io/badge/Apache_Kafka-Event_Streaming-231F20?style=for-the-badge&logo=apachekafka&logoColor=white)
![PostgreSQL 16](https://img.shields.io/badge/PostgreSQL-16-4169E1?style=for-the-badge&logo=postgresql&logoColor=white)
<br/>
![Python 3](https://img.shields.io/badge/Python-3-3776AB?style=for-the-badge&logo=python&logoColor=white)
![FastAPI](https://img.shields.io/badge/FastAPI-009688?style=for-the-badge&logo=fastapi&logoColor=white)
![scikit-learn](https://img.shields.io/badge/scikit_learn-F7931E?style=for-the-badge&logo=scikit-learn&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?style=for-the-badge&logo=docker&logoColor=white)

[Mimari](#sistem-mimarisi-tr) · [Özellikler](#ozellikler-tr) · [Teknolojiler](#️-teknolojiler) · [Etkileşimli Prototype](#-etkileşimli-prototype) · [Veritabanı](#veritabani-tr) · [Lisans](#lisans-tr)

</div>

---

## 📖 Proje Hakkında
Bu proje, mikroservisler arasında güvenli ve hata toleranslı bir para transferi sürecini simüle eder. Dağıtık işlemleri güvenli bir şekilde yönetmek için **Apache Kafka** üzerinde **Saga Pattern (Orkestrasyon)** ve **Transactional Outbox Pattern** kullanır. Ayrıca, davranışsal anomalileri tespit etmek için **Gözetimsiz Makine Öğrenmesi (Isolation Forest)** katmanını entegre eden bir **T+1 Otomatik Mutabakat (Reconciliation) Motoru** barındırır.

## ✨ Özellikler

* **Dağıtık İşlem Yönetimi:** Transfer yaşam döngüsünü ve otomatik telafi (compensation) işlemlerini yöneten merkezi Saga Orkestratörü.
* **At-Least-Once Mesajlaşma:** Polling tabanlı Transactional Outbox, Inbox deduplication ve idempotent consumer yaklaşımı. Tekrarlı mesaj teslimi mümkündür ve tüketici tarafında güvenli şekilde yönetilir.
* **T+1 Mutabakat:** Önceki takvim gününe ait transfer ve banka ledger kayıtlarının salt okunur servis API'leri üzerinden karşılaştırılması.
* **ML Anomali Tespiti:** Mutabakat sürecine entegre edilmiş FastAPI ve Isolation Forest tabanlı anomali skorlama.
* **Güvenlik:** Keycloak tabanlı OIDC kimlik doğrulama, rol tabanlı yetkilendirme, servisler arası client credentials ve Redis tabanlı rate limiting.
* **Operasyon ve Gözlemlenebilirlik:** Yöneticiye özel Demo Merkezi, kontrollü hata senaryoları, Prometheus metrikleri ve Grafana dashboard'ları.
* **Frontend:** React ve TypeScript uygulaması; Docker multi-stage build ve Nginx ile servis edilir.

## 🛠️ Teknolojiler

* **Backend:** Java 21, Spring Boot 3, Quarkus 3
* **Frontend:** React, TypeScript, Vite, Tailwind CSS
* **Mesajlaşma:** Apache Kafka
* **Veritabanı:** PostgreSQL 16, servis başına ayrı veritabanı
* **Güvenlik:** Keycloak, OAuth2/OIDC, JWT
* **Makine Öğrenmesi:** Python, FastAPI, scikit-learn, Isolation Forest
* **Gözlemlenebilirlik:** Prometheus, Grafana, Kafka Exporter, Redis Exporter
* **Altyapı:** Docker, Docker Compose, Nginx, Redis

## 📅 T+1 Mutabakat Mantığı

Zamanlanmış mutabakat görevi varsayılan olarak her gün **03:00 Europe/Istanbul** saatinde çalışır.

Her çalıştırmada bir önceki **takvim günü** seçilir:

`businessDate = LocalDate.now(zoneId).minusDays(1)`

Mutabakat dönemi, seçilen tarihin yerel saatle gece yarısından (dahil) sonraki günün gece yarısına (hariç) kadar uzanır.

Mevcut uygulama takvim günü mantığını kullanır. Hafta sonları ve resmi tatiller atlanmaz; ayrıca bir banka iş günü takvimi uygulanmaz.

Zamanlama ve saat dilimi şu ortam değişkenleriyle yapılandırılabilir:

* `RECONCILIATION_SCHEDULE_ENABLED`
* `RECONCILIATION_SCHEDULE_CRON`
* `RECONCILIATION_TIME_ZONE`

Yetkili API üzerinden manuel mutabakat da başlatılabilir.

## 🔄 Mesajlaşma ve Teslimat Semantiği

Servisler polling tabanlı Transactional Outbox ve idempotent mesaj tüketicileri kullanır.

* İşlem değişikliği ile ilgili Outbox kaydı aynı yerel veritabanı transaction'ı içerisinde saklanır.
* Outbox relay, bekleyen mesajları Kafka'ya gönderir.
* Kafka yayınlaması başarılı olup Outbox durum güncellemesi başarısız olursa mesaj tekrar gönderilebilir.
* Tüketiciler Inbox ve idempotency mekanizmalarıyla aynı iş işleminin tekrar uygulanmasını engeller.
* Kafka mesaj anahtarı olarak transferin correlation ID değeri kullanılır.

Mesajlaşma modeli **at-least-once teslimat ve idempotent işleme** yaklaşımına dayanır. Dağıtık exactly-once teslimat garantisi iddia edilmez.

## 🚀 Etkileşimli Prototype

Prototype'ın tamamını GitHub Pages üzerinden canlı olarak inceleyebilirsiniz.

<p align="center"> <a href="https://erayyalman.github.io/fault-tolerant-money-transfer/"> <strong>→ Canlı Interactive Prototype'ı Aç ←</strong> </a> </p>

## 📊 Performans Karşılaştırma Raporu

Detaylı performans karşılaştırma raporu aşağıdaki bağlantıda mevcuttur:

[Performans Karşılaştırma Raporu](docs/performance/benchmark-report.html)

<a id="sistem-mimarisi-tr"></a>
## 🏗️ Sistem Mimari Çizimleri

| 🏛️ Ana Mimari | 🔄 Saga State Machine |
|---|---|
| <img src="docs/Bank-Transfer-Initiation.png" width="450"/> | <img src="docs/Distributed-Transfer-Saga-State-Machine.png" width="450"/> |

| 🕵️ T+1 Mutabakat (Reconciliation) | 🧠 ML Anomali Boru Hattı |
|---|---|
| <img src="docs/Nightly-Reconciliation-Engine-Flow-Architecture.png" width="450"/> | <img src="docs/ML-Anomaly-Scoring-Integration-Pipeline.png" width="450"/> |

<a id="veritabani-tr"></a>
## 🗄️ Veritabanı Mimarisi

Her servis kendi veritabanına sahip ve yöneticisidir (**Database-per-Service**).

1. `transfer_db` — Transfer Service
2. `payment_a_db` — Payment Service A
3. `payment_b_db` — Payment Service B
4. `reconciliation_db` — Reconciliation Service
5. `keycloak` — Keycloak kimlik depolaması

<a id="lisans-tr"></a>
## 📄 Lisans
Bu proje, yukarıda metni bulunan **MIT Lisansı** altında Eray Yalman (2026) tarafından lisanslanmıştır. İlgili haklar ve kısıtlamalar için İngilizce lisans metnini inceleyebilirsiniz.