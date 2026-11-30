package com.xnotes.ailasso.core

/**
 * Minimal JSON reader (objects -> `Map`, arrays -> `List`, numbers -> `Double`, plus `String`, `Boolean`, `null`).
 * The core must run on the JVM and on Android without `org.json` (a JVM-only dependency there), and the only
 * inputs are `tokenizer.json` and stroke files, so a few dozen lines beat a library.
 */
object MiniJson {
    fun parse(text: String): Any? {
        val p = Parser(text)
        val v = p.value()
        p.skipWs()
        require(p.atEnd()) { "trailing characters at ${p.pos}" }
        return v
    }

    @Suppress("UNCHECKED_CAST")
    fun obj(v: Any?): Map<String, Any?> = v as Map<String, Any?>

    @Suppress("UNCHECKED_CAST")
    fun list(v: Any?): List<Any?> = v as List<Any?>

    private class Parser(private val s: String) {
        var pos = 0

        fun atEnd() = pos >= s.length

        fun skipWs() {
            while (pos < s.length && s[pos].isWhitespace()) pos++
        }

        fun value(): Any? {
            skipWs()
            require(pos < s.length) { "unexpected end" }
            return when (val c = s[pos]) {
                '{' -> objectValue()
                '[' -> arrayValue()
                '"' -> string()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", null)
                else -> if (c == '-' || c.isDigit()) number() else error("unexpected '$c' at $pos")
            }
        }

        private fun literal(word: String, v: Any?): Any? {
            require(s.startsWith(word, pos)) { "bad literal at $pos" }
            pos += word.length
            return v
        }

        private fun number(): Double {
            val start = pos
            while (pos < s.length && (s[pos].isDigit() || s[pos] in "+-.eE")) pos++
            return s.substring(start, pos).toDouble()
        }

        private fun string(): String {
            pos++ // opening quote
            val sb = StringBuilder()
            while (true) {
                require(pos < s.length) { "unterminated string" }
                val c = s[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> sb.append(escape())
                    else -> sb.append(c)
                }
            }
        }

        private fun escape(): Char {
            val e = s[pos++]
            return when (e) {
                'n' -> '\n'
                't' -> '\t'
                'r' -> '\r'
                'b' -> '\b'
                'f' -> '\u000c'
                'u' ->
                    s
                        .substring(pos, pos + 4)
                        .toInt(16)
                        .toChar()
                        .also { pos += 4 }
                else -> e // '"', '\\', '/'
            }
        }

        private fun arrayValue(): List<Any?> {
            pos++
            val out = ArrayList<Any?>()
            skipWs()
            if (s[pos] == ']') return out.also { pos++ }
            while (true) {
                out.add(value())
                skipWs()
                if (s[pos++] == ']') return out
            }
        }

        private fun objectValue(): Map<String, Any?> {
            pos++
            val out = LinkedHashMap<String, Any?>()
            skipWs()
            if (s[pos] == '}') return out.also { pos++ }
            while (true) {
                skipWs()
                val k = string()
                skipWs()
                require(s[pos++] == ':') { "expected ':' at $pos" }
                out[k] = value()
                skipWs()
                if (s[pos++] == '}') return out
            }
        }
    }
}
