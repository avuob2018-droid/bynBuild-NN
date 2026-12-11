package com.ghostx.apk

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipFile

data class Finding(val isMethod: Boolean, val text: String, val category: String, val prob: Int, val dex: String)
data class Report(
    val name: String, val size: Long, val dexCount: Int,
    val methods: Int, val strings: Int, val libs: Int, val findings: List<Finding>
) {
    val priority get() = findings.count { it.prob >= 85 }
}

private class Rule(val cat: String, val w: Int, val re: Regex)

private val BASE = listOf(
    Rule("اشتراكات وفوترة", 88, Regex("billing|subscription|purchase|inapp|ispremium|ispro\\b|isvip|entitlement|skudetails|revenuecat|license", RegexOption.IGNORE_CASE)),
    Rule("مفاتيح وأسرار", 95, Regex("api[_-]?key|secret|token|passw(or)?d|bearer|AIza[0-9A-Za-z_-]{20,}", RegexOption.IGNORE_CASE)),
    Rule("تشفير", 70, Regex("cipher|\\bAES\\b|\\bRSA\\b|messagedigest|secretkeyspec|base64|crypto", RegexOption.IGNORE_CASE)),
    Rule("شبكة وروابط", 60, Regex("https?://|okhttp|retrofit|httpurlconnection|webview", RegexOption.IGNORE_CASE)),
    Rule("تحقق وحماية", 80, Regex("verify|signature|checksignatures|isrooted|emulator|debugger|integrity|safetynet", RegexOption.IGNORE_CASE)),
    Rule("إعلانات", 40, Regex("admob|interstitial|rewarded|applovin|unityads", RegexOption.IGNORE_CASE)),
    Rule("بيانات وأذونات", 50, Regex("sharedpreferences|getdeviceid|android_id|READ_|WRITE_|getlocation", RegexOption.IGNORE_CASE))
)
private val GAME = Rule("محرك لعبة", 55, Regex("unity|il2cpp|cocos|unreal|libgame|libmono", RegexOption.IGNORE_CASE))

object Analyzer {
    private fun score(t: String, rules: List<Rule>): Pair<String, Int>? {
        var best: Rule? = null; var n = 0
        for (r in rules) if (r.re.containsMatchIn(t)) { n++; if (best == null || r.w > best.w) best = r }
        return best?.let { it.cat to minOf(99, it.w + (n - 1) * 3) }
    }

    /** تحليل ساكن فقط: قراءة جداول النصوص والدوال من ملفات DEX دون تنفيذ أي شيء. */
    fun analyze(file: File, name: String, game: Boolean, onStep: (String) -> Unit): Report {
        val rules = if (game) BASE + GAME else BASE
        val dexRe = Regex("classes\\d*\\.dex")
        ZipFile(file).use { zip ->
            val dexes = zip.entries().asSequence().filter { dexRe.matches(it.name) }.toList()
            if (dexes.isEmpty()) error("لم يُعثر على classes.dex داخل الملف")
            val libs = zip.entries().asSequence().count { it.name.startsWith("lib/") && it.name.endsWith(".so") }
            val out = ArrayList<Finding>(); val seen = HashSet<String>()
            var mc = 0; var sc = 0
            for ((i, e) in dexes.withIndex()) {
                onStep("تحليل ${e.name} (${i + 1}/${dexes.size})…")
                val b = zip.getInputStream(e).readBytes()
                val bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
                val ss = bb.getInt(0x38); val so = bb.getInt(0x3C); val to = bb.getInt(0x44)
                val ms = bb.getInt(0x58); val mo = bb.getInt(0x5C)
                val strs = Array(ss) { k ->
                    var p = bb.getInt(so + k * 4)
                    while (b[p].toInt() and 0x80 != 0) p++
                    p++
                    var q = p
                    while (q < b.size && b[q].toInt() != 0) q++
                    String(b, p, q - p, Charsets.UTF_8)
                }
                mc += ms; sc += ss
                for (k in 0 until ms) {
                    val o = mo + k * 8
                    val cls = strs[bb.getInt(to + (bb.getShort(o).toInt() and 0xFFFF) * 4)]
                    val m = cls + "->" + strs[bb.getInt(o + 4)]
                    score(m, rules)?.let { (c, p) -> if (seen.add("m$m")) out += Finding(true, m, c, p, e.name) }
                }
                for (s in strs) {
                    if (s.length < 4) continue
                    score(s, rules)?.let { (c, p) -> if (seen.add("s$s")) out += Finding(false, s.take(400), c, p, e.name) }
                }
            }
            out.sortByDescending { it.prob }
            return Report(name, file.length(), dexes.size, mc, sc, libs, out)
        }
    }
}
