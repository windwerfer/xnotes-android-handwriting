package com.xnotes.ailasso.core

/**
 * The model's WordLevel tokenizer (`tokenizer.json`): 687 whitespace-delimited KaTeX tokens. Only decoding is
 * needed; special tokens are dropped, as `tok.decode(ids, skip_special_tokens=True)` does.
 */
class LatexTokenizer private constructor(private val tokens: Array<String?>, private val special: BooleanArray) {
    val vocabSize get() = tokens.size
    val bosId get() = BOS
    val eosId get() = EOS
    val padId get() = PAD

    /** Space-joined Texo tokens (what the python `tok.decode` returns). */
    fun decodeTexo(ids: List<Int>): String =
        ids.filter { it in tokens.indices && !special[it] && tokens[it] != null }.joinToString(" ") { tokens[it]!! }

    /** Ids -> canonical LaTeX. */
    fun decode(ids: List<Int>): String = LatexNormalizer.fromTexo(decodeTexo(ids))

    companion object {
        const val BOS = 0
        const val PAD = 1
        const val EOS = 2

        fun parse(json: String): LatexTokenizer {
            val root = MiniJson.obj(MiniJson.parse(json))
            val vocab = MiniJson.obj(MiniJson.obj(root["model"])["vocab"])
            val size = (vocab.values.maxOfOrNull { (it as Double).toInt() } ?: -1) + 1
            val tokens = arrayOfNulls<String>(size)
            for ((k, v) in vocab) tokens[(v as Double).toInt()] = k
            val special = BooleanArray(size)
            for (a in MiniJson.list(root["added_tokens"] ?: emptyList<Any?>())) {
                val t = MiniJson.obj(a)
                val id = (t["id"] as Double).toInt()
                if (id < size && t["special"] == true) special[id] = true
                if (id < size && tokens[id] == null) tokens[id] = t["content"] as String
            }
            return LatexTokenizer(tokens, special)
        }
    }
}
