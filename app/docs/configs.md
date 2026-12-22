# Default Configuration

## Sidecar Config

Overridable by `/etc/zextras/service-discover/carbonio-tasks.env`, one `KEY=value` per line.
Invalid values are ignored and the default is used.
The service-discover hcl is generated from a packaged template by `carbonio-tasks-setup`, which applies the changes: do not edit the hcl by hand.

| Key | Default | Description |
| --- | ------- | ----------- |
| `CHECK_TIMEOUT` | `1s` | Timeout of the Consul health check |
| `CHECK_INTERVAL` | `5s` | Interval between two Consul health checks |

## Logging Config

Logs are visible by default with `journalctl -u carbonio-tasks`.

Overridable by `/etc/carbonio/tasks/config.properties`

| Key | Default | Description |
| --- | ------- | ----------- |
| `quarkus.log.level` | `INFO` | Root log level: OFF, FATAL, ERROR, WARN, INFO, DEBUG, TRACE or ALL |
| `quarkus.log.console.format` | `%d{yyyy-MM-dd HH:mm:ss,SSS} %-5p [%c] (%t) %s%e%n` | Format of the console lines (journald); %d{...} sets the date and time |
| `quarkus.log.file.enabled` | `false` | Enables the log file |
| `quarkus.log.file.path` | `quarkus.log` | Path of the log file; must be absolute and writable by the user the service runs as, e.g. /var/log/carbonio/tasks/tasks.log; the relative default resolves against / and cannot be written |
| `quarkus.log.file.format` | `%d{yyyy-MM-dd HH:mm:ss,SSS} %h %N[%i] %-5p [%c{3.}] (%t) %s%e%n` | Format of the log file lines; %d{...} sets the date and time |
| `quarkus.log.file.rotation.max-file-size` | `10M` | Size at which the log file is rotated |
| `quarkus.log.file.rotation.max-backup-index` | `5` | Number of rotated log files kept |

## Networking Config

Overridable by `/etc/carbonio/tasks/config.properties`

| Key | Default | Description |
| --- | ------- | ----------- |
| `carbonio.metrics.usage.refresh-interval` | `1h` | Refresh interval of every usage gauge. Read at startup: change it and restart. Quarkus duration such as 1h, 30m or PT6H, at least one second. Required when the service defines usage gauges |
| `carbonio.postgresql.host` | `127.78.0.16` | Host of the PostgreSQL upstream (sidecar) |
| `carbonio.postgresql.port` | `20000` | Port of the PostgreSQL upstream (sidecar) |
| `carbonio.service-discover.host` | `127.0.0.1` | Host of the local Consul agent |
| `carbonio.service-discover.port` | `8500` | HTTP port of the local Consul agent |
| `carbonio.service.host` | `127.78.0.16` | Address the HTTP server of the service binds to |
| `carbonio.service.port` | `10000` | Port the HTTP server of the service listens on |
| `carbonio.user-management.host` | `127.78.0.16` | Host of the carbonio-user-management upstream (sidecar) |
| `carbonio.user-management.port` | `20001` | Port of the carbonio-user-management upstream (sidecar) |

## Application Config

Overridable by Consul KV

| Key | Default | If not set | Description |
| --- | ------- | ---------- | ----------- |
| `carbonio-tasks/database/credentials/db-name` | *(not set)* | Startup fails; always set by the database bootstrap | Name of the PostgreSQL database |
| `carbonio-tasks/database/credentials/db-password` | *(not set)* | Startup fails; always set by the database bootstrap | Password of the PostgreSQL user |
| `carbonio-tasks/database/credentials/db-username` | *(not set)* | Startup fails; always set by the database bootstrap | Name of the PostgreSQL user |
| `carbonio-tasks/database/db-pool-foreground-validation` | *(not set)* | 500 milliseconds | Idle time after which a connection is validated when borrowed, in milliseconds |
| `carbonio-tasks/database/db-pool-idle-timeout` | *(not set)* | Quarkus default: 5 minutes | Interval at which idle pooled connections are removed, in milliseconds |
| `carbonio-tasks/database/db-pool-leak-detection` | *(not set)* | Quarkus default: disabled | Interval after which a connection held too long is reported as leaked, in milliseconds |
| `carbonio-tasks/database/db-pool-max-lifetime` | *(not set)* | Quarkus default: no limit | Max lifetime of a pooled connection, in milliseconds |
| `carbonio-tasks/database/db-pool-max-size` | *(not set)* | Quarkus default: 50 | Max connections in the database pool |
| `carbonio-tasks/database/db-pool-min-size` | *(not set)* | Quarkus default: 0 | Min connections kept open in the database pool |
| `carbonio-tasks/server/idle-timeout` | *(not set)* | Quarkus default: 30 minutes | Idle HTTP connection timeout, in seconds |
| `carbonio-tasks/server/max-connections` | *(not set)* | Quarkus default: no limit | Max concurrent HTTP connections accepted by the server |
| `carbonio-tasks/server/max-threads` | *(not set)* | Quarkus default: max(8 x CPUs, 200) | Max threads of the Quarkus worker pool that runs blocking HTTP endpoints and GraphQL; service-specific pools are not affected |
| `carbonio-tasks/server/queue-size` | *(not set)* | Quarkus default: unbounded | Max requests queued waiting for a Quarkus worker thread; service-specific pools are not affected |

