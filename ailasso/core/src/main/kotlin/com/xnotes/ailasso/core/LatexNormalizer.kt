package com.xnotes.ailasso.core

/**
 * Port of `hw/normalize.py` (canonical LaTeX style) and `hw/latex_tok.py` `from_texo`: the model emits Texo's
 * vocabulary, a few names of which are stored under a synonym, and the canonical form is what the user sees.
 * Behaviour, quirks included, follows the Python line by line.
 */
object LatexNormalizer {
    private val TOK = Regex("""\\begin\{[a-zA-Z*]+\}|\\end\{[a-zA-Z*]+\}|\\[a-zA-Z]+|\\.|\S""")

    private val FUNCS =
        listOf(
            "arcsin",
            "arccos",
            "arctan",
            "sinh",
            "cosh",
            "tanh",
            "coth",
            "sin",
            "cos",
            "tan",
            "cot",
            "sec",
            "csc",
            "log",
            "ln",
            "lg",
            "exp",
            "lim",
            "max",
            "min",
            "sup",
            "inf",
            "det",
            "gcd",
        )
    private val FUNC_RE = Regex(FUNCS.sortedByDescending { it.length }.joinToString("|"))

    private val SYN =
        mapOf(
            "\\infin" to "\\infty",
            "\\rarr" to "\\rightarrow",
            "\\to" to "\\rightarrow",
            "\\Rarr" to "\\Rightarrow",
            "\\implies" to "\\Rightarrow",
            "\\larr" to "\\leftarrow",
            "\\gets" to "\\leftarrow",
            "\\harr" to "\\leftrightarrow",
            "\\Harr" to "\\Leftrightarrow",
            "\\iff" to "\\Leftrightarrow",
            "\\empty" to "\\emptyset",
            "\\varnothing" to "\\emptyset",
            "\\dag" to "\\dagger",
            "\\ge" to "\\geq",
            "\\le" to "\\leq",
            "\\ne" to "\\neq",
            "\\geqslant" to "\\geq",
            "\\leqslant" to "\\leq",
            "\\lbrace" to "\\{",
            "\\rbrace" to "\\}",
            "\\vert" to "|",
            "\\lvert" to "|",
            "\\rvert" to "|",
            "\\dfrac" to "\\frac",
            "\\tfrac" to "\\frac",
            "\\land" to "\\wedge",
            "\\lor" to "\\vee",
            "\\lnot" to "\\neg",
            "\\ast" to "*",
        )
    private val DROP =
        setOf(
            "\\left",
            "\\right",
            "\\middle",
            "\\big",
            "\\Big",
            "\\bigg",
            "\\Bigg",
            "\\bigl",
            "\\bigr",
            "\\Bigl",
            "\\Bigr",
            "\\biggl",
            "\\biggr",
            "\\Biggl",
            "\\Biggr",
            "\\displaystyle",
            "\\textstyle",
            "\\scriptstyle",
            "\\,",
            "\\;",
            "\\:",
            "\\!",
            "\\ ",
            "\\quad",
            "\\qquad",
            "\\limits",
            "\\nolimits",
        )
    private val UNWRAP = setOf("\\mathrm", "\\operatorname", "\\text", "\\textrm", "\\mathit", "\\textit", "\\rm")
    private val MATRIX_ENVS: Map<String, Pair<String, String>?> =
        mapOf(
            "matrix" to null,
            "pmatrix" to Pair("(", ")"),
            "bmatrix" to Pair("[", "]"),
            "Bmatrix" to Pair("\\{", "\\}"),
            "vmatrix" to Pair("|", "|"),
            "Vmatrix" to Pair("\\|", "\\|"),
            "array" to null,
            "smallmatrix" to null,
        )

    private val CANON_TO_TEXO =
        mapOf(
            "\\infty" to "\\infin",
            "\\rightarrow" to "\\rarr",
            "\\Rightarrow" to "\\Rarr",
            "\\leftarrow" to "\\larr",
            "\\Leftrightarrow" to "\\Harr",
            "\\leftrightarrow" to "\\harr",
            "\\emptyset" to "\\empty",
            "\\dagger" to "\\dag",
            "\\begin{matrix}" to "\\begin{array}",
            "\\end{matrix}" to "\\end{array}",
        )
    private val TEXO_TO_CANON = CANON_TO_TEXO.entries.associate { it.value to it.key }

    private fun isAlpha1(s: String) = s.length == 1 && s[0].isLetter()

    private fun groupEnd(t: List<String>, i: Int): Int {
        var depth = 0
        for (j in i until t.size) {
            if (t[j] == "{") depth++
            if (t[j] == "}") depth--
            if (depth == 0) return j
        }
        return t.size - 1
    }

    private fun funcsInLetters(t: List<String>): MutableList<String> {
        val out = ArrayList<String>()
        var i = 0
        while (i < t.size) {
            if (isAlpha1(t[i])) {
                var j = i
                while (j < t.size && isAlpha1(t[j])) j++
                val run = t.subList(i, j).joinToString("")
                var pos = 0
                for (m in FUNC_RE.findAll(run)) {
                    for (c in run.substring(pos, m.range.first)) out.add(c.toString())
                    out.add("\\" + m.value)
                    pos = m.range.last + 1
                }
                for (c in run.substring(pos)) out.add(c.toString())
                i = j
            } else {
                out.add(t[i])
                i++
            }
        }
        return out
    }

    private fun pass(t: List<String>): MutableList<String> {
        val out = ArrayList<String>()
        var i = 0
        while (i < t.size) {
            var x = t[i]
            x = SYN[x] ?: x
            if (x in DROP) {
                i++
                continue
            }
            if (x == "\\ldots" || x == "\\dots" || x == "\\dotso" || x == "\\dotsc") {
                out.addAll(listOf(".", ".", "."))
                i++
                continue
            }
            if (x in UNWRAP && i + 1 < t.size && t[i + 1] == "{") {
                val j = groupEnd(t, i + 1)
                var inner: List<String> = pass(t.subList(i + 2, j))
                if (x == "\\operatorname") inner = inner.filter { it != "*" }
                out.addAll(funcsInLetters(inner))
                i = j + 1
                continue
            }
            if (x.startsWith("\\begin{") || x.startsWith("\\end{")) {
                val env = x.substring(x.indexOf('{') + 1, x.length - 1).trimEnd('*')
                if (MATRIX_ENVS.containsKey(env)) {
                    val delim = MATRIX_ENVS[env]
                    if (x.startsWith("\\begin")) {
                        if (delim != null) out.add(delim.first)
                        out.add("\\begin{matrix}")
                        i++
                        if (env == "array" && i < t.size && t[i] == "{") i = groupEnd(t, i) + 1 // drop column spec
                        continue
                    }
                    out.add("\\end{matrix}")
                    if (delim != null) out.add(delim.second)
                    i++
                    continue
                }
            }
            if (x == "'") { // primes -> ^{\prime...}
                var k = i
                while (k < t.size && t[k] == "'") k++
                out.add("^")
                out.add("{")
                repeat(k - i) { out.add("\\prime") }
                out.add("}")
                i = k
                continue
            }
            if ((x == "_" || x == "^") && i + 1 < t.size) {
                val nxt = SYN[t[i + 1]] ?: t[i + 1]
                if (nxt != "{") {
                    if (nxt in DROP || nxt in UNWRAP || nxt.startsWith("\\begin")) {
                        out.add(x)
                        i++
                        continue
                    }
                    out.add(x)
                    out.add("{")
                    out.add(nxt)
                    out.add("}")
                    i += 2
                    continue
                }
            }
            out.add(x)
            i++
        }
        return out
    }

    /** Python `_merge_supers`, including its quirk of dropping the second `\prime`. */
    private fun mergeSupers(t: List<String>): List<String> {
        val out = ArrayList<String>()
        for (x in t) {
            out.add(x)
            val n = out.size
            if (n >= 8 &&
                out.subList(n - 8, n - 4) == listOf("^", "{", "\\prime", "}") &&
                out.subList(n - 4, n - 2) == listOf("^", "{") &&
                out[n - 2] == "\\prime" &&
                out[n - 1] == "}"
            ) {
                for (k in 0 until 4) out.removeAt(n - 5) // del out[-5:-1]
            }
        }
        return out
    }

    fun tokens(latex: String): List<String> {
        var t: List<String> = TOK.findAll(latex).map { it.value }.toList()
        t = pass(t)
        t = funcsInLetters(t)
        return mergeSupers(t)
    }

    /** `detok`: join tokens, with a space only where a letter would otherwise run into a preceding `\command`. */
    fun detok(t: List<String>): String {
        val out = StringBuilder()
        for (x in t) {
            if (out.isNotEmpty() && endsWithCommand(out) && x[0].isLetter()) out.append(' ')
            out.append(x)
        }
        return out.toString()
    }

    private fun endsWithCommand(s: CharSequence): Boolean {
        var i = s.length
        while (i > 0 && s[i - 1] in 'a'..'z' || i > 0 && s[i - 1] in 'A'..'Z') i--
        return i < s.length && i > 0 && s[i - 1] == '\\'
    }

    fun normalize(latex: String): String = detok(tokens(latex))

    /** `from_texo`: Texo token string (space separated model output) -> canonical LaTeX. */
    fun fromTexo(spaced: String): String = normalize(
        detok(
            spaced
                .trim()
                .split(Regex("\\s+"))
                .filter { it.isNotEmpty() }
                .map { TEXO_TO_CANON[it] ?: it },
        ),
    )
}
