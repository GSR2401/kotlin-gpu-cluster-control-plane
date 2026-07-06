package com.shreyas.gpucontrol

import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong

class ClusterService {
    private val nodes = ConcurrentHashMap<String, GpuNode>()
    private val jobs = ConcurrentHashMap<String, GpuJob>()
    private val events = CopyOnWriteArrayList<ClusterEvent>()

    private val schedulingAttempts = AtomicLong(0)
    private val successfulPlacements = AtomicLong(0)
    private val jobRequeues = AtomicLong(0)
    private val nodeFailures = AtomicLong(0)

    @Synchronized
    fun registerNode(node: GpuNode): GpuNode {
        require(node.id.isNotBlank()) { "node id is required" }
        require(node.gpuModel.isNotBlank()) { "gpuModel is required" }
        require(node.totalGpus > 0) { "totalGpus must be greater than zero" }
        require(node.zone.isNotBlank()) { "zone is required" }
        require(nodes.putIfAbsent(node.id, node) == null) { "node '${node.id}' already exists" }
        record("NODE_REGISTERED", "Registered ${node.id} with ${node.totalGpus} ${node.gpuModel} GPUs in ${node.zone}")
        reconcile()
        return node.copy()
    }

    @Synchronized
    fun submitJob(job: GpuJob): GpuJob {
        require(job.id.isNotBlank()) { "job id is required" }
        require(job.name.isNotBlank()) { "job name is required" }
        require(job.requestedGpus > 0) { "requestedGpus must be greater than zero" }
        require(jobs.putIfAbsent(job.id, job) == null) { "job '${job.id}' already exists" }
        record("JOB_SUBMITTED", "Submitted ${job.id} requesting ${job.requestedGpus} GPUs at priority ${job.priority}")
        reconcile()
        return jobs.getValue(job.id).copy()
    }

    @Synchronized
    fun failNode(nodeId: String): GpuNode {
        val node = nodes[nodeId] ?: throw NoSuchElementException("node '$nodeId' not found")
        if (node.status == NodeStatus.OFFLINE) return node.copy()

        node.status = NodeStatus.OFFLINE
        nodeFailures.incrementAndGet()
        record("NODE_FAILED", "Node $nodeId marked OFFLINE")

        jobs.values
            .filter { it.status == JobStatus.RUNNING && it.assignedNodeId == nodeId }
            .forEach { job ->
                job.status = JobStatus.QUEUED
                job.assignedNodeId = null
                job.startedAt = null
                jobRequeues.incrementAndGet()
                record("JOB_REQUEUED", "Requeued ${job.id} after $nodeId failed")
            }

        node.usedGpus = 0
        reconcile()
        return node.copy()
    }

    @Synchronized
    fun recoverNode(nodeId: String): GpuNode {
        val node = nodes[nodeId] ?: throw NoSuchElementException("node '$nodeId' not found")
        node.status = NodeStatus.HEALTHY
        record("NODE_RECOVERED", "Node $nodeId returned to HEALTHY")
        reconcile()
        return node.copy()
    }

    @Synchronized
    fun drainNode(nodeId: String): GpuNode {
        val node = nodes[nodeId] ?: throw NoSuchElementException("node '$nodeId' not found")
        node.status = NodeStatus.DRAINING
        record("NODE_DRAINING", "Node $nodeId is no longer accepting new jobs")
        return node.copy()
    }

    @Synchronized
    fun completeJob(jobId: String): GpuJob {
        val job = jobs[jobId] ?: throw NoSuchElementException("job '$jobId' not found")
        require(job.status == JobStatus.RUNNING) { "job '$jobId' is not running" }

        val node = job.assignedNodeId?.let(nodes::get)
        if (node != null) {
            node.usedGpus = (node.usedGpus - job.requestedGpus).coerceAtLeast(0)
        }

        job.status = JobStatus.COMPLETED
        job.completedAt = Instant.now()
        record("JOB_COMPLETED", "Completed $jobId and released ${job.requestedGpus} GPUs")
        reconcile()
        return job.copy()
    }

    @Synchronized
    fun reconcile(): Int {
        var scheduled = 0
        val queued = jobs.values
            .filter { it.status == JobStatus.QUEUED }
            .sortedWith(compareByDescending<GpuJob> { it.priority }.thenBy { it.createdAt })

        for (job in queued) {
            schedulingAttempts.incrementAndGet()
            val node = nodes.values
                .asSequence()
                .filter { it.status == NodeStatus.HEALTHY && it.freeGpus >= job.requestedGpus }
                .minWithOrNull(compareBy<GpuNode> { it.freeGpus - job.requestedGpus }.thenBy { it.id })
                ?: continue

            node.usedGpus += job.requestedGpus
            job.status = JobStatus.RUNNING
            job.assignedNodeId = node.id
            job.startedAt = Instant.now()
            scheduled += 1
            successfulPlacements.incrementAndGet()
            record("JOB_SCHEDULED", "Scheduled ${job.id} on ${node.id}; ${node.freeGpus} GPUs remain")
        }
        return scheduled
    }

    fun listNodes(): List<GpuNode> = nodes.values.map { it.copy() }.sortedBy { it.id }

    fun listJobs(): List<GpuJob> = jobs.values.map { it.copy() }
        .sortedWith(compareBy<GpuJob> { it.createdAt }.thenBy { it.id })

    fun listEvents(limit: Int = 100): List<ClusterEvent> = events.takeLast(limit.coerceIn(1, 1000)).reversed()

    fun snapshot(): ClusterSnapshot = ClusterSnapshot(listNodes(), listJobs(), listEvents())

    fun isReady(): Boolean = true

    fun prometheusMetrics(): String {
        val nodeCopies = listNodes()
        val jobCopies = listJobs()
        val totalGpus = nodeCopies.sumOf { it.totalGpus }
        val allocatedGpus = nodeCopies.sumOf { it.usedGpus }

        return buildString {
            appendLine("# HELP gpu_control_nodes_total Number of registered GPU nodes by status.")
            appendLine("# TYPE gpu_control_nodes_total gauge")
            NodeStatus.entries.forEach { status ->
                appendLine("gpu_control_nodes_total{status=\"$status\"} ${nodeCopies.count { it.status == status }}")
            }
            appendLine("# HELP gpu_control_gpus_total Total GPU capacity.")
            appendLine("# TYPE gpu_control_gpus_total gauge")
            appendLine("gpu_control_gpus_total $totalGpus")
            appendLine("# HELP gpu_control_gpus_allocated Allocated GPU capacity.")
            appendLine("# TYPE gpu_control_gpus_allocated gauge")
            appendLine("gpu_control_gpus_allocated $allocatedGpus")
            appendLine("# HELP gpu_control_jobs_total Number of jobs by status.")
            appendLine("# TYPE gpu_control_jobs_total gauge")
            JobStatus.entries.forEach { status ->
                appendLine("gpu_control_jobs_total{status=\"$status\"} ${jobCopies.count { it.status == status }}")
            }
            appendLine("# HELP gpu_control_scheduling_attempts_total Scheduler placement attempts.")
            appendLine("# TYPE gpu_control_scheduling_attempts_total counter")
            appendLine("gpu_control_scheduling_attempts_total ${schedulingAttempts.get()}")
            appendLine("# HELP gpu_control_successful_placements_total Successful job placements.")
            appendLine("# TYPE gpu_control_successful_placements_total counter")
            appendLine("gpu_control_successful_placements_total ${successfulPlacements.get()}")
            appendLine("# HELP gpu_control_job_requeues_total Jobs requeued after failures.")
            appendLine("# TYPE gpu_control_job_requeues_total counter")
            appendLine("gpu_control_job_requeues_total ${jobRequeues.get()}")
            appendLine("# HELP gpu_control_node_failures_total Simulated node failures.")
            appendLine("# TYPE gpu_control_node_failures_total counter")
            appendLine("gpu_control_node_failures_total ${nodeFailures.get()}")
        }
    }

    private fun record(type: String, message: String) {
        events += ClusterEvent(type = type, message = message)
    }
}
