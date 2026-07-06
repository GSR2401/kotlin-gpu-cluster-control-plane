package com.shreyas.gpucontrol

fun main() {
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080
    val clusterService = ClusterService()

    if (System.getenv("SEED_DEMO_DATA")?.toBooleanStrictOrNull() != false) {
        clusterService.registerNode(GpuNode("gpu-h100-a", "H100", 8, zone = "us-west-1a"))
        clusterService.registerNode(GpuNode("gpu-a100-b", "A100", 4, zone = "us-west-1b"))
    }

    val api = HttpApi(clusterService, port)
    api.start()
    println("GPU Cluster Control Plane listening on http://0.0.0.0:$port")
    println("Health: http://localhost:$port/health")
    println("Metrics: http://localhost:$port/metrics")

    Runtime.getRuntime().addShutdownHook(Thread {
        println("Shutting down GPU Cluster Control Plane")
        api.stop(1)
    })
}
