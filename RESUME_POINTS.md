# Resume Points

## Recommended two-bullet version

- Built a Kotlin GPU-cluster control-plane simulator using Java 21 virtual threads and thread-safe REST services for node registration, workload submission, health checks, operational events, and Prometheus metrics.
- Engineered priority-aware best-fit scheduling and automatic failure reconciliation to requeue workloads after node outages and prevent GPU over-allocation under 100 concurrent submissions; validated reliability with 6 automated tests and productionized with Docker, Kubernetes, HPA, NetworkPolicy, and GitHub Actions CI.

## Three-bullet version

- Developed a Kotlin/JVM control-plane service for shared GPU infrastructure, exposing REST APIs to register nodes, submit AI workloads, inspect cluster state, and monitor health and capacity through Prometheus-compatible metrics.
- Designed a priority-aware best-fit scheduler with atomic capacity allocation, node draining, job completion, and automatic workload requeue and rescheduling after simulated node failures.
- Verified allocation safety under 100 concurrent submissions with 6 automated tests and packaged the service with Docker, Kubernetes rolling deployments, liveness/readiness probes, HPA, NetworkPolicy, ServiceMonitor, and CI automation.

## Interview explanation

I built a small GPU-cluster control plane in Kotlin. Users can register GPU nodes and submit training or inference jobs through REST APIs. The scheduler prioritizes urgent jobs and uses a best-fit strategy, so it chooses the node that leaves the least unused GPU capacity. I also added failure handling: when a node goes offline, its running jobs are requeued and automatically placed on healthy nodes. The service uses virtual threads for HTTP concurrency, synchronized state changes to prevent over-allocation, Prometheus metrics, Docker, Kubernetes manifests, and automated tests.
