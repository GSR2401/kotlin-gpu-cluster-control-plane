# GPU Cluster Control Plane — Kotlin

A portfolio-ready control-plane simulator for operating shared GPU infrastructure. It models GPU nodes, accepts AI workload requests, schedules jobs using a best-fit strategy, requeues workloads after node failures, and exposes Prometheus-compatible metrics.

## Why this project

The project mirrors the work of infrastructure product teams that operate GPU clusters: resource-aware scheduling, failure recovery, health endpoints, metrics, containerization, Kubernetes deployment, CI, and operational runbooks.

## Features

- Register and inspect GPU nodes across zones
- Submit prioritized GPU jobs
- Best-fit scheduling to reduce GPU fragmentation
- Automatic requeue and rescheduling when a node fails
- Job completion and GPU-capacity release
- Thread-safe in-memory state for concurrent requests
- Java 21 virtual-thread HTTP server
- Health, readiness, event, and Prometheus metrics endpoints
- Docker, Kubernetes, NetworkPolicy, HPA, CI, tests, and runbook

## Architecture

```text
Client / Operator
       |
       v
Kotlin HTTP API
       |
       +--> ClusterService ----> Node registry
       |          |------------> Job queue
       |          |------------> Best-fit scheduler
       |          |------------> Failure reconciler
       |
       +--> Metrics / Health / Events
```

The application intentionally uses only the Kotlin/JDK standard library, so the core can run without a framework. A Gradle build is included for normal IDE and CI usage.

## Run locally

### Option 1: Included shell script

Requires JDK 21 and `kotlinc`.

```bash
./scripts/run.sh
```

### Option 2: Gradle

```bash
gradle run
```

The API starts on `http://localhost:8080`.

## Run tests

```bash
./scripts/test.sh
```

## Quick demo

Register two nodes:

```bash
curl -X POST http://localhost:8080/nodes \
  -H 'Content-Type: application/json' \
  -d '{"id":"gpu-a","gpuModel":"H100","totalGpus":8,"zone":"us-west-1a"}'

curl -X POST http://localhost:8080/nodes \
  -H 'Content-Type: application/json' \
  -d '{"id":"gpu-b","gpuModel":"A100","totalGpus":4,"zone":"us-west-1b"}'
```

Submit jobs:

```bash
curl -X POST http://localhost:8080/jobs \
  -H 'Content-Type: application/json' \
  -d '{"id":"train-001","name":"llm-fine-tuning","requestedGpus":4,"priority":10}'

curl -X POST http://localhost:8080/jobs \
  -H 'Content-Type: application/json' \
  -d '{"id":"serve-001","name":"inference-server","requestedGpus":2,"priority":20}'
```

Inspect state:

```bash
curl http://localhost:8080/nodes
curl http://localhost:8080/jobs
curl http://localhost:8080/events
curl http://localhost:8080/metrics
```

Simulate failure and recovery:

```bash
curl -X POST http://localhost:8080/nodes/gpu-a/fail
curl -X POST http://localhost:8080/nodes/gpu-a/recover
```

Complete a job:

```bash
curl -X POST http://localhost:8080/jobs/train-001/complete
```

## API

| Method | Path | Purpose |
|---|---|---|
| GET | `/health` | Liveness check |
| GET | `/ready` | Readiness check |
| GET | `/nodes` | List GPU nodes |
| POST | `/nodes` | Register a GPU node |
| POST | `/nodes/{id}/fail` | Mark node offline and requeue its jobs |
| POST | `/nodes/{id}/recover` | Recover node and reconcile queued jobs |
| GET | `/jobs` | List workloads |
| POST | `/jobs` | Submit workload |
| POST | `/jobs/{id}/complete` | Complete job and release GPUs |
| POST | `/reconcile` | Trigger scheduler reconciliation |
| GET | `/events` | View operational events |
| GET | `/metrics` | Prometheus text metrics |

## Production extensions

- Replace in-memory state with PostgreSQL and an append-only event log
- Integrate Kubernetes API for real Pod/Job placement
- Add authentication, RBAC, quotas, and multi-tenancy
- Add idempotency keys and optimistic concurrency control
- Export OpenTelemetry traces and Grafana dashboards
- Add Kafka or NATS for durable scheduling events
- Implement GPU topology, MIG slices, and affinity constraints
