/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.core

/**
 * The JSON of the preset files: values are Map<String, Any?> (in order),
 * List<Any?>, String, Long, Double, Boolean or null. Strict RFC 8259, with
 * a limit on nesting; duplicate keys are an error.
 */
object Json {
    class ParseException(message: String) : Exception(message)

    fun parse(text: String): Any? {
        val parser = Parser(text)
        parser.skipSpace()
        val value = parser.value(0)
        parser.skipSpace()
        if (!parser.atEnd()) throw parser.error("text after the value")
        return value
    }

    fun write(value: Any?, indent: String = "  "): String =
        StringBuilder().also { writeValue(it, value, indent, "") }.append('\n').toString()

    private fun writeValue(out: StringBuilder, value: Any?, indent: String, prefix: String) {
        when (value) {
            null -> out.append("null")
            is Boolean -> out.append(value)
            is Int, is Long -> out.append(value)
            is Double -> {
                require(value.isFinite()) { "JSON has no $value" }
                out.append(value)
            }
            is String -> writeString(out, value)
            is Map<*, *> -> {
                if (value.isEmpty()) {
                    out.append("{}")
                    return
                }
                out.append("{\n")
                val inner = prefix + indent
                value.entries.forEachIndexed { i, (k, v) ->
                    out.append(inner)
                    writeString(out, k as String)
                    out.append(": ")
                    writeValue(out, v, indent, inner)
                    if (i < value.size - 1) out.append(',')
                    out.append('\n')
                }
                out.append(prefix).append('}')
            }
            is List<*> -> {
                // Arrays of numbers stay on one line: coefficient tables.
                if (value.all { it is Number }) {
                    out.append('[')
                    value.forEachIndexed { i, v ->
                        if (i > 0) out.append(", ")
                        writeValue(out, v, indent, prefix)
                    }
                    out.append(']')
                    return
                }
                out.append("[\n")
                val inner = prefix + indent
                value.forEachIndexed { i, v ->
                    out.append(inner)
                    writeValue(out, v, indent, inner)
                    if (i < value.size - 1) out.append(',')
                    out.append('\n')
                }
                out.append(prefix).append(']')
            }
            else -> throw IllegalArgumentException("not a JSON value: ${value::class}")
        }
    }

    private fun writeString(out: StringBuilder, s: String) {
        out.append('"')
        for (c in s) {
            when {
                c == '"' -> out.append("\\\"")
                c == '\\' -> out.append("\\\\")
                c == '\n' -> out.append("\\n")
                c == '\r' -> out.append("\\r")
                c == '\t' -> out.append("\\t")
                c < ' ' || c == ' ' || c == ' ' ->
                    out.append(String.format("\\u%04x", c.code))
                else -> out.append(c)
            }
        }
        out.append('"')
    }

    private class Parser(private val s: String) {
        private var i = 0

        fun atEnd() = i >= s.length

        fun error(what: String) = ParseException("$what at offset $i")

        fun skipSpace() {
            while (i < s.length && s[i] in " \t\r\n") i++
        }

        fun value(depth: Int): Any? {
            if (depth > MAX_DEPTH) throw error("too deeply nested")
            if (atEnd()) throw error("missing value")
            return when (s[i]) {
                '{' -> obj(depth)
                '[' -> array(depth)
                '"' -> string()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", null)
                else -> number()
            }
        }

        private fun literal(word: String, value: Any?): Any? {
            if (!s.startsWith(word, i)) throw error("unexpected character")
            i += word.length
            return value
        }

        private fun obj(depth: Int): Map<String, Any?> {
            i++
            val map = LinkedHashMap<String, Any?>()
            skipSpace()
            if (!atEnd() && s[i] == '}') {
                i++
                return map
            }
            while (true) {
                skipSpace()
                if (atEnd() || s[i] != '"') throw error("expected a key")
                val key = string()
                skipSpace()
                if (atEnd() || s[i] != ':') throw error("expected ':'")
                i++
                skipSpace()
                if (map.containsKey(key)) throw error("duplicate key \"$key\"")
                map[key] = value(depth + 1)
                skipSpace()
                if (atEnd()) throw error("unterminated object")
                when (s[i++]) {
                    ',' -> continue
                    '}' -> return map
                    else -> {
                        i--
                        throw error("expected ',' or '}'")
                    }
                }
            }
        }

        private fun array(depth: Int): List<Any?> {
            i++
            val list = ArrayList<Any?>()
            skipSpace()
            if (!atEnd() && s[i] == ']') {
                i++
                return list
            }
            while (true) {
                skipSpace()
                list.add(value(depth + 1))
                skipSpace()
                if (atEnd()) throw error("unterminated array")
                when (s[i++]) {
                    ',' -> continue
                    ']' -> return list
                    else -> {
                        i--
                        throw error("expected ',' or ']'")
                    }
                }
            }
        }

        fun string(): String {
            i++
            val out = StringBuilder()
            while (true) {
                if (atEnd()) throw error("unterminated string")
                val c = s[i++]
                when {
                    c == '"' -> return out.toString()
                    c == '\\' -> {
                        if (atEnd()) throw error("unterminated string")
                        when (val e = s[i++]) {
                            '"', '\\', '/' -> out.append(e)
                            'b' -> out.append('\b')
                            'f' -> out.append('\u000c')
                            'n' -> out.append('\n')
                            'r' -> out.append('\r')
                            't' -> out.append('\t')
                            'u' -> {
                                if (i + 4 > s.length) throw error("bad escape")
                                val hex = s.substring(i, i + 4)
                                if (!hex.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
                                    throw error("bad escape")
                                }
                                out.append(hex.toInt(16).toChar())
                                i += 4
                            }
                            else -> throw error("bad escape")
                        }
                    }
                    c < ' ' -> throw error("control character in a string")
                    else -> out.append(c)
                }
            }
        }

        private fun number(): Any {
            val start = i
            if (i < s.length && s[i] == '-') i++
            if (i >= s.length || !s[i].isDigit()) throw error("unexpected character")
            if (s[i] == '0') i++ else while (i < s.length && s[i].isDigit()) i++
            var integral = true
            if (i < s.length && s[i] == '.') {
                integral = false
                i++
                if (i >= s.length || !s[i].isDigit()) throw error("bad number")
                while (i < s.length && s[i].isDigit()) i++
            }
            if (i < s.length && (s[i] == 'e' || s[i] == 'E')) {
                integral = false
                i++
                if (i < s.length && (s[i] == '+' || s[i] == '-')) i++
                if (i >= s.length || !s[i].isDigit()) throw error("bad number")
                while (i < s.length && s[i].isDigit()) i++
            }
            val text = s.substring(start, i)
            if (integral) text.toLongOrNull()?.let { return it }
            return text.toDouble()
        }

        companion object {
            const val MAX_DEPTH = 32
        }
    }
}
