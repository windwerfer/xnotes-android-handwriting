package com.xnotes.mathrec

import org.json.JSONObject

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
            val root = JSONObject(json)
            val vocab = root.getJSONObject("model").getJSONObject("vocab")
            var size = 0
            for (k in vocab.keys()) size = maxOf(size, vocab.getInt(k) + 1)
            val tokens = arrayOfNulls<String>(size)
            for (k in vocab.keys()) tokens[vocab.getInt(k)] = k
            val special = BooleanArray(size)
            val added = root.optJSONArray("added_tokens")
            if (added != null) for (i in 0 until added.length()) {
                val a = added.getJSONObject(i)
                val id = a.getInt("id")
                if (id < size && a.optBoolean("special")) special[id] = true
                if (id < size && tokens[id] == null) tokens[id] = a.getString("content")
            }
            return LatexTokenizer(tokens, special)
        }
    }
}
