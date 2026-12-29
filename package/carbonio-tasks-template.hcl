// SPDX-FileCopyrightText: 2023 Zextras <https://www.zextras.com>
//
// SPDX-License-Identifier: AGPL-3.0-only


// Generated from the packaged template by carbonio-tasks-setup and, in the sidecar image,
// at container start: local edits to this file are overwritten.
// To change the values, set them in /etc/zextras/service-discover/carbonio-tasks.env
// (KEY=value lines; in the sidecar image, container environment variables).
// Invalid values fall back to the defaults printed at the end of carbonio-tasks-setup.

{{ $duration := "^([0-9]+(ns|us|ms|s|m|h))+$" -}}
{{ $check_timeout := "1s" }}{{ if env "CHECK_TIMEOUT" | regexMatch $duration }}{{ $check_timeout = env "CHECK_TIMEOUT" }}{{ end -}}
{{ $check_interval := "5s" }}{{ if env "CHECK_INTERVAL" | regexMatch $duration }}{{ $check_interval = env "CHECK_INTERVAL" }}{{ end -}}
services {
  check {
    http     = "http://127.78.0.16:10000/q/health/live"
    method   = "GET"
    timeout  = "{{ $check_timeout }}"
    interval = "{{ $check_interval }}"
  }
  meta = {
    prom_port = "21511"
  }
  tags = [
    "prometheus-exporter"
  ]
  connect {
    sidecar_service {
      proxy {
        local_service_address = "127.78.0.16"
        expose {
          paths = [
            {
              path            = "/internal/metrics",
              local_path_port = 10000
              listener_port   = 21511
            }
          ]
        }
        upstreams = [
          {
            destination_name   = "carbonio-tasks-db"
            local_bind_address = "127.78.0.16"
            local_bind_port    = 20000
          },
          {
            destination_name   = "carbonio-user-management"
            local_bind_address = "127.78.0.16"
            local_bind_port    = 20001
          }
        ]
      }
    }
  }
  name = "carbonio-tasks"
  port = 10000
}
