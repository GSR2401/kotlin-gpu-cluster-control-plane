package com.shreyas.gpucontrol

private class JsonParser(private val source: String) {
    private var index = 0

    fun parseObject(): Map<String, Any?> {
        skipWhitespace()
        expect('{')
        val result = linkedMapOf<String, Any?>()
        skipWhitespace()
        if (peek() == '}') {
            index++
            return result
        }
        while (true) {
            skipWhitespace()
            val key = parseString()
            skipWhitespace()
            expect(':')
            skipWhitespace()
            result[key] = parseValue()
            skipWhitespace()
            when (val next = peek()) {
                ',' -> index++
                '}' -> {
                    index++
                    return result
                }
                else -> error("expected ',' or '}' at position $index but found '$next'")
            }
        }
    }

    private fun parseValue(): Any? = when (peek()) {
        '"' -> parseString()
        't' -> parseLiteral("true", true)
        'f' -> parseLiteral("false", false)
        'n' -> parseLiteral("null", null)
        '-', in '0'..'9' -> parseNumber()
        else -> error("unsupported JSON value at position $index")
    }

    private fun parseString(): String {
        expect('"')
        val out = StringBuilder()
        while (index < source.length) {
            val c = source[index++]
            when (c) {
                '"' -> return out.toString()
                '\\' -> {
                    require(index < source.length) { "incomplete escape sequence" }
                    when (val escaped = source[index++]) {
                        '"', '\\', '/' -> out.append(escaped)
                        'b' -> out.append('\b')
                        'f' -> out.append('\u000C')
                        'n' -> out.append('\n')
                        'r' -> out.append('\r')
                        't' -> out.append('\t')
                        'u' -> {
                            val hex = source.substring(index, index + 4)
                            out.append(hex.toInt(16).toChar())
                            index += 4
                        }
                        else -> error("invalid escape sequence \\$escaped")
                    }
                }
                else -> out.append(c)
            }
        }
        error("unterminated JSON string")
    }

    private fun parseNumber(): Number {
        val start = index
        if (peek() == '-') index++
        while (peek()?.isDigit() == true) index++
        if (peek() == '.') {
            index++
            while (peek()?.isDigit() == true) index++
        }
        val text = source.substring(start, index)
        return if ('.' in text) text.toDouble() else text.toLong()
    }

    private fun parseLiteral(text: String, value: Any?): Any? {
        require(source.startsWith(text, index)) { "invalid JSON literal at position $index" }
        index += text.length
        return value
    }

    private fun expect(expected: Char) {
        require(peek() == expected) { "expected '$expected' at position $index" }
        index++
    }

    private fun peek(): Char? = source.getOrNull(index)

    private fun skipWhitespace() {
        while (peek()?.isWhitespace() == true) index++
    }
}

fun parseJsonObject(source: String): Map<String, Any?> = JsonParser(source).parseObject()

fun json(value: Any?): String = when (value) {
    null -> "null"
    is String -> "\"${escapeJson(value)}\""
    is Number, is Boolean -> value.toString()
    is Enum<*> -> json(value.name)
    is Map<*, *> -> value.entries.joinToString(prefix = "{", postfix = "}") { (key, item) ->
        "${json(key.toString())}:${json(item)}"
    }
    is Iterable<*> -> value.joinToString(prefix = "[", postfix = "]") { json(it) }
    is GpuNode -> json(
        linkedMapOf(
            "id" to value.id,
            "gpuModel" to value.gpuModel,
            "totalGpus" to value.totalGpus,
            "usedGpus" to value.usedGpus,
            "freeGpus" to value.freeGpus,
            "status" to value.status,
            "zone" to value.zone,
        )
    )
    is GpuJob -> json(
        linkedMapOf(
            "id" to value.id,
            "name" to value.name,
            "requestedGpus" to value.requestedGpus,
            "priority" to value.priority,
            "status" to value.status,
            "assignedNodeId" to value.assignedNodeId,
            "createdAt" to value.createdAt.toString(),
            "startedAt" to value.startedAt?.toString(),
            "completedAt" to value.completedAt?.toString(),
        )
    )
    is ClusterEvent -> json(
        linkedMapOf(
            "timestamp" to value.timestamp.toString(),
            "type" to value.type,
            "message" to value.message,
        )
    )
    is ClusterSnapshot -> json(
        linkedMapOf(
            "nodes" to value.nodes,
            "jobs" to value.jobs,
            "events" to value.events,
        )
    )
    else -> json(value.toString())
}

private fun escapeJson(value: String): String = buildString {
    value.forEach { c ->
        when (c) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> append(c)
        }
    }
}

fun Map<String, Any?>.requiredString(key: String): String =
    (this[key] as? String)?.takeIf { it.isNotBlank() }
        ?: throw IllegalArgumentException("'$key' must be a non-empty string")

fun Map<String, Any?>.requiredInt(key: String): Int =
    (this[key] as? Number)?.toInt()
        ?: throw IllegalArgumentException("'$key' must be an integer")

fun Map<String, Any?>.optionalInt(key: String, default: Int): Int =
    (this[key] as? Number)?.toInt() ?: default
