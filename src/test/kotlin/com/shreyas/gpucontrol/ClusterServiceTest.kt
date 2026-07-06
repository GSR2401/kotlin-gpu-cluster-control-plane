package com.shreyas.gpucontrol

import java.util.concurrent.Callable
import java.util.concurrent.Executors

object ClusterServiceTest {
    @JvmStatic
    fun main(args: Array<String>) {
        val tests = listOf(
            "best-fit scheduling" to ::bestFitScheduling,
            "priority scheduling" to ::priorityScheduling,
            "failure requeue" to ::failureRequeue,
            "job completion releases capacity" to ::completionReleasesCapacity,
            "concurrent submissions preserve capacity" to ::concurrentSubmissionsPreserveCapacity,
            "JSON parser" to ::jsonParser,
        )

        var passed = 0
        tests.forEach { (name, test) ->
            try {
                test()
                println("PASS: $name")
                passed++
            } catch (error: Throwable) {
                println("FAIL: $name -> ${error.message}")
                throw error
            }
        }
        println("$passed/${tests.size} tests passed")
    }

    private fun bestFitScheduling() {
        val service = ClusterService()
        service.registerNode(GpuNode("eight", "H100", 8, zone = "a"))
        service.registerNode(GpuNode("four", "A100", 4, zone = "b"))
        val job = service.submitJob(GpuJob("j1", "training", 4, priority = 1))
        check(job.assignedNodeId == "four") { "expected best-fit node 'four', got ${job.assignedNodeId}" }
        check(service.listNodes().first { it.id == "four" }.usedGpus == 4)
    }

    private fun priorityScheduling() {
        val service = ClusterService()
        service.submitJob(GpuJob("low", "batch", 2, priority = 1))
        service.submitJob(GpuJob("high", "serving", 2, priority = 100))
        service.registerNode(GpuNode("node", "L40S", 2, zone = "a"))
        val jobs = service.listJobs().associateBy { it.id }
        check(jobs.getValue("high").status == JobStatus.RUNNING)
        check(jobs.getValue("low").status == JobStatus.QUEUED)
    }

    private fun failureRequeue() {
        val service = ClusterService()
        service.registerNode(GpuNode("a", "H100", 4, zone = "a"))
        service.registerNode(GpuNode("b", "H100", 4, zone = "b"))
        service.submitJob(GpuJob("j1", "training", 4, priority = 10))
        val originalNode = service.listJobs().single().assignedNodeId!!
        service.failNode(originalNode)
        val job = service.listJobs().single()
        check(job.status == JobStatus.RUNNING)
        check(job.assignedNodeId != originalNode)
        check(service.prometheusMetrics().contains("gpu_control_job_requeues_total 1"))
    }

    private fun completionReleasesCapacity() {
        val service = ClusterService()
        service.registerNode(GpuNode("a", "H100", 4, zone = "a"))
        service.submitJob(GpuJob("j1", "training", 4, priority = 10))
        service.submitJob(GpuJob("j2", "serving", 4, priority = 5))
        check(service.listJobs().first { it.id == "j2" }.status == JobStatus.QUEUED)
        service.completeJob("j1")
        check(service.listJobs().first { it.id == "j2" }.status == JobStatus.RUNNING)
        check(service.listNodes().single().usedGpus == 4)
    }

    private fun concurrentSubmissionsPreserveCapacity() {
        val service = ClusterService()
        service.registerNode(GpuNode("a", "H100", 8, zone = "a"))
        service.registerNode(GpuNode("b", "H100", 8, zone = "b"))
        val executor = Executors.newFixedThreadPool(12)
        try {
            val tasks = (1..100).map { index ->
                Callable { service.submitJob(GpuJob("job-$index", "work-$index", 1, priority = index % 5)) }
            }
            executor.invokeAll(tasks).forEach { it.get() }
        } finally {
            executor.shutdown()
        }
        val nodes = service.listNodes()
        check(nodes.all { it.usedGpus <= it.totalGpus })
        check(service.listJobs().count { it.status == JobStatus.RUNNING } == 16)
        check(service.listJobs().count { it.status == JobStatus.QUEUED } == 84)
    }

    private fun jsonParser() {
        val parsed = parseJsonObject("{\"id\":\"gpu-a\",\"totalGpus\":8,\"enabled\":true}")
        check(parsed["id"] == "gpu-a")
        check((parsed["totalGpus"] as Number).toInt() == 8)
        check(parsed["enabled"] == true)
    }
}
