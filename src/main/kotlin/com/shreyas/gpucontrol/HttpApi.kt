package com.shreyas.gpucontrol

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors

class HttpApi(
    private val clusterService: ClusterService,
    port: Int,
) {
    private val server = HttpServer.create(InetSocketAddress(port), 0).apply {
        executor = Executors.newVirtualThreadPerTaskExecutor()
        createContext("/") { exchange -> handle(exchange) }
    }

    fun start() = server.start()
    fun stop(delaySeconds: Int = 0) = server.stop(delaySeconds)

    private fun handle(exchange: HttpExchange) {
        try {
            val method = exchange.requestMethod.uppercase()
            val path = exchange.requestURI.path.trimEnd('/').ifBlank { "/" }
            val segments = path.split('/').filter { it.isNotBlank() }

            when {
                method == "GET" && path == "/" -> respondJson(exchange, 200, mapOf(
                    "service" to "kotlin-gpu-cluster-control-plane",
                    "version" to "1.0.0",
                    "documentation" to "See README.md",
                ))
                method == "GET" && path == "/health" -> respondJson(exchange, 200, mapOf("status" to "UP"))
                method == "GET" && path == "/ready" -> respondJson(exchange, if (clusterService.isReady()) 200 else 503, mapOf("ready" to clusterService.isReady()))
                method == "GET" && path == "/nodes" -> respondJson(exchange, 200, clusterService.listNodes())
                method == "POST" && path == "/nodes" -> createNode(exchange)
                method == "GET" && path == "/jobs" -> respondJson(exchange, 200, clusterService.listJobs())
                method == "POST" && path == "/jobs" -> createJob(exchange)
                method == "GET" && path == "/events" -> respondJson(exchange, 200, clusterService.listEvents())
                method == "GET" && path == "/snapshot" -> respondJson(exchange, 200, clusterService.snapshot())
                method == "GET" && path == "/metrics" -> respondText(exchange, 200, clusterService.prometheusMetrics(), "text/plain; version=0.0.4")
                method == "POST" && path == "/reconcile" -> respondJson(exchange, 200, mapOf("scheduled" to clusterService.reconcile()))
                method == "POST" && segments.size == 3 && segments[0] == "nodes" && segments[2] == "fail" ->
                    respondJson(exchange, 200, clusterService.failNode(segments[1]))
                method == "POST" && segments.size == 3 && segments[0] == "nodes" && segments[2] == "recover" ->
                    respondJson(exchange, 200, clusterService.recoverNode(segments[1]))
                method == "POST" && segments.size == 3 && segments[0] == "nodes" && segments[2] == "drain" ->
                    respondJson(exchange, 200, clusterService.drainNode(segments[1]))
                method == "POST" && segments.size == 3 && segments[0] == "jobs" && segments[2] == "complete" ->
                    respondJson(exchange, 200, clusterService.completeJob(segments[1]))
                else -> respondJson(exchange, 404, mapOf("error" to "route not found", "method" to method, "path" to path))
            }
        } catch (error: IllegalArgumentException) {
            respondJson(exchange, 400, mapOf("error" to (error.message ?: "invalid request")))
        } catch (error: NoSuchElementException) {
            respondJson(exchange, 404, mapOf("error" to (error.message ?: "not found")))
        } catch (error: Exception) {
            error.printStackTrace()
            respondJson(exchange, 500, mapOf("error" to "internal server error"))
        } finally {
            exchange.close()
        }
    }

    private fun createNode(exchange: HttpExchange) {
        val body = parseJsonObject(readBody(exchange))
        val node = GpuNode(
            id = body.requiredString("id"),
            gpuModel = body.requiredString("gpuModel"),
            totalGpus = body.requiredInt("totalGpus"),
            zone = body.requiredString("zone"),
        )
        respondJson(exchange, 201, clusterService.registerNode(node))
    }

    private fun createJob(exchange: HttpExchange) {
        val body = parseJsonObject(readBody(exchange))
        val job = GpuJob(
            id = body.requiredString("id"),
            name = body.requiredString("name"),
            requestedGpus = body.requiredInt("requestedGpus"),
            priority = body.optionalInt("priority", 0),
        )
        respondJson(exchange, 201, clusterService.submitJob(job))
    }

    private fun readBody(exchange: HttpExchange): String =
        exchange.requestBody.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }

    private fun respondJson(exchange: HttpExchange, status: Int, value: Any?) =
        respondText(exchange, status, json(value), "application/json; charset=utf-8")

    private fun respondText(exchange: HttpExchange, status: Int, body: String, contentType: String) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        exchange.responseHeaders.set("Content-Type", contentType)
        exchange.responseHeaders.set("Cache-Control", "no-store")
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }
}
