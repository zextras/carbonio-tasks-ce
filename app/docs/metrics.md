# Metrics

Scraped from `GET /internal/metrics`, published to Prometheus by the sidecar `expose` path on port
21511 (Consul meta `prom_port`, tag `prometheus-exporter`). The `carbonio-proxy` intention denies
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
| `carbonio_usage_tasks_active_users_last1d`, `_last7d`, `_last30d` | | Distinct active users in the last 1, 7 or 30 days. Active means the user created a task in the window, trashed tasks included |

### Database cost

Each query runs in its own transaction with a 120 s timeout. Without dedicated indexes every usage
query would read the whole `task` table at each refresh, on every node. Migrations V3 to V6 add one
index each, so every query is answered by an index-only scan of a much narrower structure:

- `task_table_index_status_priority` on `(status, priority)`, for the tasks gauge;
- `task_table_index_active_user_id`, a partial index on `user_id` over tasks not in the trash, for the owners gauge;
- `task_table_index_created_at_user_id` on `created_at` including `user_id`, for the active users gauges: each reads only its window, at most the last 30 days;
- `task_table_index_active_reminders`, a partial index on `reminder_at` including `reminder_all_day` over tasks with a reminder and not in the trash, for the reminders gauge.

The queries are native SQL with the literal `'TRASH'`, so the planner can prove the partial index
predicates; `UsageGaugeQueryPlanIT` fails if a query stops matching its index. The indexes are built
by plain `CREATE INDEX IF NOT EXISTS` inside the migration transaction: writes on `task` wait while
an index is built, which matters only for nodes still running during a multi-node upgrade.

## Counters

| Metric | Labels | Meaning |
| ------ | ------ | ------- |
| `carbonio_tasks_creations_total` | `priority`, `reminder` | Tasks created, by priority and by presence of a reminder at creation (`true`, `false`) |
| `carbonio_tasks_status_changes_total` | `from`, `to` | Status changes of existing tasks, through `updateTask` or `trashTask`: `open` to `complete` or `trash`, `complete` to `open` or `trash`. An update that keeps the status is not counted |

## Unexpected exceptions

| Metric | Labels | Meaning |
| ------ | ------ | ------- |
| `carbonio_unexpected_exceptions_total` | `api` (`graphql`), `call` (root field), `exception` (simple class name) | Exceptions nobody handled, counted once per root field and request where SmallRye hides them behind "System error" (for example `getTask` with an id that is not a UUID). Business errors (`GraphQLException`) and validation errors are not counted. The stack trace is logged at ERROR. Series appear at the first occurrence |

## Library metrics

- GraphQL: `carbonio_graphql_operations_seconds_*` by `field`, `type`, `outcome`, `error`.
- HTTP server: `http_server_requests_seconds_*` by `method`, `uri`, `status`, `outcome`.
- Database pool: `agroal_*`.
- Process: `process_resident_memory_bytes`, `process_virtual_memory_bytes` and the Quarkus JVM and
  system binders; Tasks runs as a native image, so some JVM series (JIT, class loading) are absent.
- Usage gauge bookkeeping: `carbonio_usage_refresh_errors_total{metric}` and
  `carbonio_usage_refresh_last_success_timestamp_seconds{metric}`.
