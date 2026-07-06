# Operations Runbook

## API is not ready

1. Check `/health` and application logs.
2. Verify the process can bind to `PORT`.
3. Inspect pod status and recent events: `kubectl describe pod`.
4. Verify resource limits are not causing OOM kills or CPU starvation.

## Jobs remain queued

1. Inspect `/nodes` for healthy capacity.
2. Check whether each job requests more GPUs than any single node has available.
3. Review `/events` for failures or draining nodes.
4. Recover or add capacity, then call `POST /reconcile`.

## Node failure

1. Mark the node offline through `POST /nodes/{id}/fail`.
2. Verify affected jobs were requeued in `/events`.
3. Confirm capacity and job status in `/metrics`.
4. Repair the node, then call `POST /nodes/{id}/recover`.
5. Document the incident, impact, root cause, and preventive action.

## Capacity saturation

Alert when allocated GPUs exceed 85% for 10 minutes or queued jobs continuously increase. Add nodes, reduce workload GPU requests, or introduce quota-based admission control.
