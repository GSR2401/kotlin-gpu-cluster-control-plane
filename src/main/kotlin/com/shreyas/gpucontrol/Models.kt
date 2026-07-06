package com.shreyas.gpucontrol

import java.time.Instant

enum class NodeStatus { HEALTHY, DRAINING, OFFLINE }
enum class JobStatus { QUEUED, RUNNING, COMPLETED, FAILED }

data class GpuNode(
    val id: String,
    val gpuModel: String,
    val totalGpus: Int,
    var usedGpus: Int = 0,
    var status: NodeStatus = NodeStatus.HEALTHY,
    val zone: String,
) {
    val freeGpus: Int get() = totalGpus - usedGpus
}

data class GpuJob(
    val id: String,
    val name: String,
    val requestedGpus: Int,
    val priority: Int,
    var status: JobStatus = JobStatus.QUEUED,
    var assignedNodeId: String? = null,
    val createdAt: Instant = Instant.now(),
    var startedAt: Instant? = null,
    var completedAt: Instant? = null,
)

data class ClusterEvent(
    val timestamp: Instant = Instant.now(),
    val type: String,
    val message: String,
)

data class ClusterSnapshot(
    val nodes: List<GpuNode>,
    val jobs: List<GpuJob>,
    val events: List<ClusterEvent>,
)
