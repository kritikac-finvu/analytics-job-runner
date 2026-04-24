# analytics-job-runner

Standalone **Spring Boot** service for **Finvu ClickHouse** analytics jobs with scheduled cron and HTTP API for manual execution.

**Execution modes:**
- **Scheduled cron** - Automated runs (e.g., day 3 of each month at 03:00)
- **HTTP API** - Manual triggers via REST endpoint

## Billing log monthly export → Zoho

Exports **full raw rows** from ClickHouse **`billing_log`** per calendar month:

1. Creates temporary directory for the export month
2. Exports **one CSV file per `fiu_id`** with naming: `{fiu_id}_MM_YYYY.csv`
3. ZIPs the entire month directory: `finvu_billing_MM_YYYY.zip`
4. Uploads to Zoho WorkDrive under a month subfolder (e.g., `2026-04/`)
5. Cleans up temporary files

## Tech stack

- Java **21**, Spring Boot **3.4**
- Scheduling: `@Scheduled` cron + HTTP API for manual execution
- **clickhouse-jdbc** with Spring **`JdbcTemplate`**
- JSON logs: set `spring.profiles.active=json`

## Run locally

1. **Java 21** and **Maven 3.9+**
2. **ClickHouse** reachable from your machine
3. Export environment variables:

```bash
export CLICKHOUSE_JDBC_URL='jdbc:ch://localhost:8123/analytics_db'
export CLICKHOUSE_USER='default'
export CLICKHOUSE_PASSWORD='***'
export JOBS_BILLING_EXPORT_ENABLED=true
export JOBS_ZOHO_WORKDRIVE_ENABLED=false

mvn spring-boot:run
```

Health: `http://localhost:8080/actuator/health`

### HTTP API

```bash
# Previous month
curl -X POST http://localhost:8080/api/v1/jobs/billing/run

# Specific month
curl -X POST "http://localhost:8080/api/v1/jobs/billing/run?year=2025&month=4"
```

**Response:**
```json
{"status": "success"}
```

See [docs/HTTP_API.md](docs/HTTP_API.md) for details.

## Docker

```bash
docker build -t analytics-job-runner:latest .

docker run --rm \
  -e CLICKHOUSE_JDBC_URL -e CLICKHOUSE_USER -e CLICKHOUSE_PASSWORD \
  -e JOBS_BILLING_EXPORT_ENABLED=true \
  -e JOBS_ZOHO_WORKDRIVE_ENABLED=true \
  -e JOBS_BILLING_ZOHO_PARENT_FOLDER=<folder-id> \
  -e ZOHO_CLIENT_ID -e ZOHO_CLIENT_SECRET -e ZOHO_REFRESH_TOKEN \
  -p 8080:8080 \
  analytics-job-runner:latest
```

## Kubernetes

Deploy as long-running service:

```bash
kubectl apply -f k8s/deployment.yaml
```

Trigger jobs via HTTP:

```bash
# From inside pod
kubectl exec -it analytics-job-runner-xxxxx -n analytics -- sh
curl -X POST http://localhost:8080/api/v1/jobs/billing/run?year=2025&month=4

# From another pod (same namespace)
curl -X POST http://analytics-job-runner:8080/api/v1/jobs/billing/run?year=2025&month=4
```

## Package structure

| Package | Contents |
|---------|----------|
| `controller` | REST API (`JobTriggerController`) |
| `service` | Business logic (`BillingService`, `BillingExportOrchestrator`) |
| `repository` | ClickHouse access (`BillingLogRepository`) |
| `client` | Zoho API clients |
| `job` | Scheduled cron jobs (`BillingJob`) |
| `config` | Spring configuration |
| `util` | Helpers (CSV, ZIP, SQL) |

## Configuration

Key environment variables:

| Variable | Purpose |
|----------|---------|
| `CLICKHOUSE_JDBC_URL` | JDBC URL with database name |
| `CLICKHOUSE_USER` / `CLICKHOUSE_PASSWORD` | Credentials |
| `JOBS_BILLING_EXPORT_ENABLED` | Enable scheduled cron (true/false) |
| `JOBS_BILLING_EXPORT_CRON` | Cron expression (default: `0 3 3 * *`) |
| `JOBS_ZOHO_WORKDRIVE_ENABLED` | Enable Zoho upload (true/false) |
| `JOBS_BILLING_ZOHO_PARENT_FOLDER` | Zoho parent folder ID |
| `ZOHO_CLIENT_ID` / `ZOHO_CLIENT_SECRET` / `ZOHO_REFRESH_TOKEN` | Zoho OAuth |

## Adding new jobs

1. Create service class with job logic
2. Create scheduled job (`@Scheduled` + `@ConditionalOnProperty`)
3. Add case in `JobTriggerController` for HTTP trigger

See [docs/RUNBOOK.md](docs/RUNBOOK.md) for operations guide.

## License

Apache License 2.0 — see `LICENSE`.
