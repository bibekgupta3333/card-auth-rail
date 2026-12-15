# Infrastructure and operations

- **Docker Compose** starts the app and optionally the messaging and monitoring dependencies. Bind local admin endpoints to loopback.
- **Kafka** carries audit decisions and lifecycle events keyed by account ID. Stream relay retries can produce duplicates. Acknowledge an event only after Kafka confirms it and deduplicate at the PostgreSQL consumer.
- **Prometheus** scrapes the Spring Boot Actuator exporter. Record decision outcomes, latency histograms, and relay failures where instrumented. Use bounded labels.
- **Grafana** reads Prometheus and displays request rate, p99, and error rate. Empty panels mean the application has yet to record relevant requests.
- **Kubernetes** illustrates app probes and resource limits. Load the app image into the cluster. The Kubernetes example uses the memory profile.
- **Terraform** illustrates repeatable wiring for a demo deployment. Keep AWS resources and credentials out of the default workflow.
- **Benchmarks** run the k6 network simulator at stated rates against synthetic accounts. Report actual p50, p95, p99, throughput, and the error rate with host and workload details. The p99 budget of 50 ms and 5,000 authorizations per second are targets.

## Local operations commands

```sh
docker compose -f compose.yaml -f compose.integration.yaml -f compose.observability.yaml   --profile observability up --build --wait
kubectl kustomize infrastructure/kubernetes
terraform -chdir=infrastructure/terraform init
terraform -chdir=infrastructure/terraform plan -var='context=kind-cardguard'
```

The dashboard is available at [CardGuard operations](http://localhost:3000/d/cardguard-operations). Use either the Kubernetes manifests or the Terraform deployment against a demo cluster. The Terraform example targets a local Kubernetes context and creates no AWS resources.
