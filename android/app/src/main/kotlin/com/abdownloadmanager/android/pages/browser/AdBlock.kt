package com.abdownloadmanager.android.pages.browser

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/** EasyList + EasyPrivacy: domain rules and element hiding. Path rules are not supported. */
object AdBlock {
    /** Domains as sorted 64-bit hashes: 8 bytes each, so millions of rules fit in memory. */
    private class Domains {
        private var data = LongArray(1024)
        private var size = 0
        fun add(host: String) {
            if (size == data.size) data = data.copyOf(size * 2)
            data[size++] = hash(host)
        }
        fun seal() { data = data.copyOf(size); data.sort() }
        operator fun contains(host: String) = data.binarySearch(hash(host), 0, size) >= 0
        private fun hash(text: String) = text.fold(-3750763034362895579L) { h, c -> (h xor c.code.toLong()) * 1099511628211L }
    }

    private class Rules {
        val block = Domains()
        val thirdParty = Domains()
        val allow = Domains()
        val generic = LinkedHashSet<String>()
        val site = HashMap<String, MutableList<String>>()
        val unhide = HashMap<String, MutableList<String>>()
    }

    @Volatile var enabled = true
    @Volatile private var rules = Rules()
    private var started = false
    class Source(val name: String, val url: String, val default: Boolean = false)

    private fun adguard(name: String, id: Int, default: Boolean = false) =
        Source("AdGuard $name", "https://filters.adtidy.org/extension/ublock/filters/$id.txt", default)
    private fun ublock(name: String, file: String, default: Boolean = false) =
        Source("uBlock $name", "https://ublockorigin.github.io/uAssets/filters/$file.txt", default)

    val sources = listOf(
        Source("Persian Blocker", "https://raw.githubusercontent.com/MasterKia/PersianBlocker/main/PersianBlocker.txt", true),
        Source("EasyList", "https://easylist.to/easylist/easylist.txt", true),
        Source("EasyPrivacy", "https://easylist.to/easylist/easyprivacy.txt", true),
        adguard("Base", 2, true), adguard("Mobile Ads", 11, true), adguard("Tracking Protection", 3),
        adguard("Annoyances", 14), adguard("Popups", 19, true), adguard("Social Media", 4), adguard("URL Tracking", 17),
        adguard("Russian", 1), adguard("Spanish/Portuguese", 9), adguard("Turkish", 13),
        ublock("filters", "filters", true), ublock("Badware", "badware", true), ublock("Privacy", "privacy"),
        ublock("Unbreak", "unbreak", true), ublock("Quick fixes", "quick-fixes"), ublock("Resource abuse", "resource-abuse"),
        ublock("Annoyances", "annoyances"),
        Source("Peter Lowe", "https://pgl.yoyo.org/adservers/serverlist.php?hostformat=adblockplus&showintro=0&mimetype=plaintext", true),
        Source("Fanboy Annoyance", "https://easylist.to/easylist/fanboy-annoyance.txt"),
        Source("EasyList Cookie", "https://secure.fanboy.co.nz/fanboy-cookiemonster.txt"),
        Source("Adblock Warning Removal", "https://easylist-downloads.adblockplus.org/antiadblockfilters.txt"),
        Source("EasyList German", "https://easylist.to/easylistgermany/easylistgermany.txt"),
        Source("Indian", "https://easylist-downloads.adblockplus.org/indianlist.txt"),
        Source("ABPindo", "https://raw.githubusercontent.com/ABPindo/indonesianadblockrules/master/subscriptions/abpindo.txt"),
        Source("OISD Full", "https://big.oisd.nl/"),
        Source("1Hosts Lite", "https://raw.githubusercontent.com/badmojr/1Hosts/master/Lite/adblock.txt"),
        Source("HaGeZi Pro", "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/adblock/pro.txt"),
        Source("Malicious URLs", "https://malware-filter.gitlab.io/malware-filter/urlhaus-filter-online.txt"),
    )

    private fun prefs(context: Context) = context.getSharedPreferences("adblock", 0)
    fun isOn(context: Context, source: Source) = prefs(context).getBoolean(source.name, source.default)
    private fun file(dir: File, source: Source) = File(dir, "filter-${source.url.hashCode()}.txt")

    /** Downloads every enabled list again, without waiting for the weekly refresh. */
    fun update(context: Context) {
        val dir = context.applicationContext.filesDir
        sources.forEach { file(dir, it).setLastModified(0) }
        synchronized(this) { started = false }
        load(context)
    }

    fun setSources(context: Context, on: BooleanArray) {
        val edit = prefs(context).edit()
        sources.forEachIndexed { i, source -> edit.putBoolean(source.name, on[i]) }
        edit.apply()
        synchronized(this) { started = false }
        load(context)
    }

    @Synchronized
    fun load(context: Context) {
        if (started) return
        started = true
        val dir = context.applicationContext.filesDir
        enabled = context.getSharedPreferences("adblock", 0).getBoolean("on", true)
        val active = sources.filter { isOn(context, it) }
        thread(name = "adblock") {
            synchronized(lists) {
                parse(dir, active)
                var changed = false
                for (source in active) {
                    val file = file(dir, source)
                    if (System.currentTimeMillis() - file.lastModified() < 7 * 86_400_000L) continue
                    runCatching {
                        val tmp = File(dir, file.name + ".tmp")
                        val c = URL(source.url).openConnection() as HttpURLConnection
                        c.connectTimeout = 15_000
                        c.readTimeout = 30_000
                        check(c.responseCode == 200)
                        c.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                        check(tmp.renameTo(file))
                        changed = true
                    }
                }
                if (changed) parse(dir, active)
            }
        }
    }

    private val lists = Any()

    fun toggle(context: Context) {
        enabled = !enabled
        context.getSharedPreferences("adblock", 0).edit().putBoolean("on", enabled).apply()
    }

    private val domainRule = Regex("""^\|\|([a-z0-9.-]+)\^(\$(third-party|3p))?$""")

    private fun parse(dir: File, active: List<Source>) {
        val r = Rules()
        for (source in active) {
            val file = file(dir, source)
            if (!file.exists()) continue
            file.forEachLine { line ->
                if (line.isEmpty() || line.startsWith("!")) return@forEachLine
                val exception = line.startsWith("@@")
                val match = domainRule.find(if (exception) line.drop(2) else line)
                if (match != null) {
                    val host = match.groupValues[1]
                    when {
                        exception -> r.allow.add(host)
                        match.groupValues[2].isNotEmpty() -> r.thirdParty.add(host)
                        else -> r.block.add(host)
                    }
                    return@forEachLine
                }
                val hide = line.indexOf("##")
                val show = line.indexOf("#@#")
                val at = if (hide >= 0) hide else show
                if (at < 0) return@forEachLine
                val selector = line.substring(at + if (hide >= 0) 2 else 3)
                if (selector.startsWith("+js") || ":-abp" in selector || ":has-text" in selector || '{' in selector) return@forEachLine
                val domains = line.substring(0, at)
                if (domains.isEmpty()) {
                    if (hide >= 0) r.generic.add(selector)
                } else {
                    val map = if (hide >= 0) r.site else r.unhide
                    domains.split(',').filter { !it.startsWith("~") }.forEach { map.getOrPut(it) { mutableListOf() }.add(selector) }
                }
            }
        }
        listOf("doubleclick.net", "googlesyndication.com", "yektanet.com", "tapsell.ir", "mediaad.org").forEach { r.block.add(it) }
        r.block.seal(); r.thirdParty.seal(); r.allow.seal()
        rules = r
    }

    private fun parents(host: String) = generateSequence(host) { it.substringAfter('.', "").takeIf { p -> '.' in p } }

    fun blocks(host: String?, pageHost: String?): Boolean {
        if (!enabled || host == null) return false
        val r = rules
        val names = parents(host).toList()
        if (names.any { it in r.allow }) return false
        if (names.any { it in r.block }) return true
        val third = pageHost != null && parents(pageHost).last() != names.last()
        return third && names.any { it in r.thirdParty }
    }

    fun hideScript(pageHost: String?): String? {
        if (!enabled || pageHost == null) return null
        val r = rules
        val names = parents(pageHost).toList()
        val shown = names.flatMap { r.unhide[it].orEmpty() }.toHashSet()
        val selectors = r.generic.asSequence().filter { it !in shown }.take(30_000).toList() + names.flatMap { r.site[it].orEmpty() }
        if (selectors.isEmpty()) return null
        // small groups, so one selector the WebView rejects only drops its own group
        val css = selectors.chunked(50).joinToString("") { it.joinToString(",") + "{display:none!important}" }
        return "(function(){var s=document.createElement('style');s.textContent=" +
            org.json.JSONObject.quote(css) + ";document.documentElement.appendChild(s)})()"
    }

    private val extensions = listOf("mp4", "webm", "mkv", "mov", "flv", "mp3", "m4a", "m3u8")
    fun isMedia(path: String?): Boolean = path?.substringAfterLast('.')?.lowercase() in extensions

    /** Finds players in the page and in same-origin frames. */
    const val SCAN_SCRIPT = "(function(){var o=[];function f(w){try{w.document.querySelectorAll('video,audio,source').forEach(function(e){var u=e.currentSrc||e.src;if(u&&u.indexOf('http')==0)o.push(u)});" +
        "w.performance.getEntriesByType('resource').forEach(function(e){if(/\\.(m3u8|mp4|webm|mkv|mp3|m4a)(\\?|$)/i.test(e.name))o.push(e.name)});" +
        "for(var i=0;i<w.frames.length;i++)f(w.frames[i])}catch(x){}}f(window);return o})()"
}
