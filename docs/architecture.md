# Architecture Notes

## Scheduling

Queued jobs are ordered by priority and submission time. The scheduler chooses the healthy node that leaves the smallest amount of unused GPU capacity after placement. This best-fit strategy reduces fragmentation and increases the chance that larger workloads can be scheduled later.

## Failure recovery

When a node is marked offline, every running job assigned to that node is atomically moved back to the queue. The failed node's allocation is reset, a requeue metric is incremented, and reconciliation attempts to place those jobs on remaining healthy nodes.

## Concurrency

The HTTP layer uses Java 21 virtual threads. Cluster mutations are synchronized so capacity checks and allocations occur atomically. Concurrent maps provide safe snapshot reads, while copies are returned to callers so external code cannot mutate internal state.

## Observability

The service provides:

- `/health` for liveness
- `/ready` for readiness
- `/metrics` for Prometheus scraping
- `/events` for operator-readable scheduling and incident history

Metrics cover capacity, allocation, job states, scheduling attempts, successful placements, node failures, and requeues.

## Production data model

The in-memory maps are replaceable with PostgreSQL tables for nodes, jobs, allocations, and an append-only event log. Scheduler ownership can be protected with leader election or transactional advisory locks. Events can be delivered through Kafka or NATS to decouple reconciliation, notifications, and audit processing.
