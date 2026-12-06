# Observability stub (PGLT)

Containers only. Full scrape / log ship / OTLP wiring is a follow-up task.

| Service | Image | Host port |
|---------|-------|-----------|
| Prometheus | `prom/prometheus:v3.16.0` | `19090` |
| Grafana | `grafana/grafana:13.3.2` | `13000` |
| Loki | `grafana/loki:3.7.11` | `13100` |
| Tempo | `grafana/tempo:2.8.2` | `13200` (OTLP `14317`/`14318`) |

```bash
docker compose -f infra/docker-compose.yml --profile observability up -d
```

Grafana: http://localhost:13000 (admin / admin). Datasource provisioning comes later.
