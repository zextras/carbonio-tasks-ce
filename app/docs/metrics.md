# Metrics

Scraped from `GET /internal/metrics`, published to Prometheus by the sidecar `expose` path on port
21503 (Consul meta `prom_port`, tag `prometheus-exporter`). The `carbonio-proxy` intention denies
`/internal`, so the endpoint is not reachable through the public proxy. Every series carries
`service="carbonio-tasks"`.

The usage gauges are database-wide and refreshed every `carbonio.metrics.usage.refresh-interval`;
a gauge appears after its first successful refresh and keeps its last value if a later refresh
fails. The counters are in-memory, start at 0 on every boot, every series exists from startup and
they are incremented only after the transaction of the request commits.

## Usage gauges

| Metric | Labels | Meaning |
| ------ | ------ | ------- |
| `carbonio_usage_tasks_tasks` | `status`, `priority` | Tasks by `status` (`open`, `complete`, `trash`) and `priority` (`low`, `medium`, `high`). Every combination exists, at 0 when empty |
| `carbonio_usage_tasks_reminders` | `state`, `all_day` | Reminders of tasks not in the trash. `state`: `upcoming` (reminder time in the future) or `past`. `all_day`: `true` or `false` |
| `carbonio_usage_tasks_owners` | | Distinct users owning at least one task not in the trash |
| `carbonio_usage_tasks_active_creators_last30d` | | Distinct users who created a task in the last 30 days, trashed tasks included |

Each query runs in its own transaction with a 120 s timeout. The table holds one row per task, so
the queries scan it; no index was added for them.

## Counters

| Metric | Labels | Meaning |
| ------ | ------ | ------- |
| `carbonio_tasks_creations_total` | `priority`, `reminder` | Tasks created, by priority and by presence of a reminder at creation (`true`, `false`) |
| `carbonio_tasks_status_changes_total` | `from`, `to` | Status changes of existing tasks, through `updateTask` or `trashTask`: `open` to `complete` or `trash`, `complete` to `open` or `trash`. An update that keeps the status is not counted |

## Library metrics

- GraphQL: `carbonio_graphql_operations_seconds_*` by `field`, `type`, `outcome`, `error`.
- HTTP server: `http_server_requests_seconds_*` by `method`, `uri`, `status`, `outcome`.
- Database pool: `agroal_*`.
- Process: `process_resident_memory_bytes`, `process_virtual_memory_bytes` and the Quarkus JVM and
  system binders; Tasks runs as a native image, so some JVM series (JIT, class loading) are absent.
- Usage gauge bookkeeping: `carbonio_usage_refresh_errors_total{metric}` and
  `carbonio_usage_refresh_last_success_timestamp_seconds{metric}`.
