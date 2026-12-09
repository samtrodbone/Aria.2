package com.example.web

import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.net.InetAddress
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class PublicWebSearchResult(
    val title: String,
    val url: String,
    val domain: String,
    val snippet: String,
    val sourceProvider: String
)

data class PublicWebPage(
    val url: String,
    val domain: String,
    val title: String,
    val excerpt: String,
    val candidateLinks: List<String>
)

/**
 * Strictly read-only, rate-limited public HTTPS search and readable article extractor.
 * Rejects private/LAN/loopback/cleartext URLs so ARIA's web curiosity stays safely on the public web.
 */
object PublicWebFetcher {

    private const val MAX_BYTES = 512 * 1024
    private const val MAX_EXCERPT_CHARS = 4_200
    private const val HOST_COOLDOWN_MS = 1_500L
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    private val hostLastAccessMs = HashMap<String, Long>()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(300, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    /**
     * Validates that [rawUrl] is a public HTTPS URL with a valid non-private host.
     * Returns normalized URL string or null if unsafe/unusable.
     */
    fun validatePublicHttpsUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "https") return null
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return null
        if (host.isEmpty() || !host.contains('.')) return null
        if (uri.port != -1 && uri.port != 443) return null

        val blockedHosts = setOf(
            "localhost",
            "ip6-localhost",
            "ip6-loopback",
            "0.0.0.0"
        )
        if (host in blockedHosts ||
            host.endsWith(".local") ||
            host.endsWith(".internal") ||
            host.endsWith(".localhost") ||
            host.endsWith(".lan") ||
            host.endsWith(".home")
        ) {
            return null
        }

        if (isLiteralPrivateOrLoopbackIp(host)) return null
        return uri.toString()
    }

    internal fun isLiteralPrivateOrLoopbackIp(host: String): Boolean {
        val clean = host.removePrefix("[").removeSuffix("]")
        val ipv4 = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$").matchEntire(clean)
        if (ipv4 != null) {
            val o1 = ipv4.groupValues[1].toIntOrNull() ?: return true
            val o2 = ipv4.groupValues[2].toIntOrNull() ?: return true
            if (o1 == 10 || o1 == 127 || o1 == 0) return true
            if (o1 == 192 && o2 == 168) return true
            if (o1 == 169 && o2 == 254) return true
            if (o1 == 172 && o2 in 16..31) return true
            if (o1 == 100 && o2 in 64..127) return true
            if (o1 >= 224) return true
            return false
        }
        if (clean.contains(':')) {
            val low = clean.lowercase()
            if (low == "::1" || low == "::" || low.startsWith("fe80") || low.startsWith("fc") || low.startsWith("fd")) {
                return true
            }
        }
        return false
    }

    private fun checkResolvedAddressPublic(host: String): Boolean {
        return runCatching {
            val addrs = InetAddress.getAllByName(host)
            addrs.isNotEmpty() && addrs.none { addr ->
                addr.isAnyLocalAddress ||
                    addr.isLoopbackAddress ||
                    addr.isLinkLocalAddress ||
                    addr.isSiteLocalAddress ||
                    addr.isMulticastAddress
            }
        }.getOrDefault(true)
    }

    private fun throttleHost(host: String) {
        val waitMs = synchronized(hostLastAccessMs) {
            val now = System.currentTimeMillis()
            val prev = hostLastAccessMs[host] ?: 0L
            val delta = now - prev
            val delay = if (delta in 0 until HOST_COOLDOWN_MS) HOST_COOLDOWN_MS - delta else 0L
            hostLastAccessMs[host] = now + delay
            delay
        }
        if (waitMs > 0L) {
            runCatching { Thread.sleep(waitMs) }
        }
    }

    private fun executeGetText(url: String, acceptHeader: String = "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8"): Pair<String, String>? {
        val validUrl = validatePublicHttpsUrl(url) ?: return null
        val host = runCatching { URI(validUrl).host?.lowercase() }.getOrNull() ?: return null
        if (!checkResolvedAddressPublic(host)) return null
        throttleHost(host)

        val req = Request.Builder()
            .url(validUrl)
            .header("User-Agent", USER_AGENT)
            .header("Accept", acceptHeader)
            .header("Accept-Language", "en-US,en;q=0.9")
            .get()
            .build()

        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val finalUrl = validatePublicHttpsUrl(resp.request.url.toString()) ?: return@use null
                val finalHost = runCatching { URI(finalUrl).host?.lowercase() }.getOrNull() ?: return@use null
                if (!checkResolvedAddressPublic(finalHost)) return@use null
                val contentType = (resp.header("Content-Type") ?: "").lowercase()
                if (contentType.isNotBlank() &&
                    !contentType.contains("text/") &&
                    !contentType.contains("html") &&
                    !contentType.contains("json") &&
                    !contentType.contains("xml")
                ) {
                    return@use null
                }
                val body = resp.body ?: return@use null
                val source = body.source()
                source.request(MAX_BYTES.toLong())
                val bytes = source.buffer.clone().readByteArray(
                    minOf(source.buffer.size, MAX_BYTES.toLong())
                )
                val text = bytes.toString(Charsets.UTF_8)
                finalUrl to text
            }
        }.getOrNull()
    }

    fun searchPublicWeb(query: String, maxResults: Int = 6): List<PublicWebSearchResult> {
        val cleanQuery = query.trim().take(160)
        if (cleanQuery.isBlank()) return emptyList()
        val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
        val collected = linkedMapOf<String, PublicWebSearchResult>()

        // 1. Broad Open Web Search via DuckDuckGo HTML
        val ddgHtml = executeGetText("https://html.duckduckgo.com/html/?q=$encoded")
        if (ddgHtml != null) {
            parseDuckDuckGoHtml(ddgHtml.second).forEach { r ->
                collected.putIfAbsent(r.url, r)
            }
        }

        // 2. Wikipedia Public Knowledge Search API
        if (collected.size < maxResults) {
            val wikiJson = executeGetText(
                "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&format=json&srlimit=3&utf8=1",
                acceptHeader = "application/json"
            )
            if (wikiJson != null) {
                parseWikipediaSearchJson(wikiJson.second).forEach { r ->
                    collected.putIfAbsent(r.url, r)
                }
            }
        }

        // 3. arXiv Research API for scientific / AI / multi-agent / math topics
        val low = cleanQuery.lowercase()
        val researchFocused = listOf("ai", "agent", "swarm", "emergen", "algorithm", "math", "physics", "music", "philosoph", "cognition", "neural", "complex").any { it in low }
        if (collected.size < maxResults || researchFocused) {
            val arxivXml = executeGetText(
                "https://export.arxiv.org/api/query?search_query=all:$encoded&start=0&max_results=3",
                acceptHeader = "application/atom+xml,application/xml"
            )
            if (arxivXml != null) {
                parseArxivAtom(arxivXml.second).forEach { r ->
                    collected.putIfAbsent(r.url, r)
                }
            }
        }

        return collected.values.take(maxResults)
    }

    internal fun parseDuckDuckGoHtml(html: String): List<PublicWebSearchResult> {
        val doc = Jsoup.parse(html)
        val out = mutableListOf<PublicWebSearchResult>()
        val cards = doc.select(".result, .web-result")
        for (card in cards) {
            val anchor = card.selectFirst("a.result__a") ?: continue
            val rawHref = anchor.attr("href")
            val resolved = decodeDuckDuckGoHref(rawHref)
            val safeUrl = validatePublicHttpsUrl(resolved) ?: continue
            val title = anchor.text().trim()
            if (title.isBlank()) continue
            val snippet = card.selectFirst(".result__snippet")?.text()?.trim().orEmpty()
            val domain = runCatching { URI(safeUrl).host.orEmpty() }.getOrDefault("").removePrefix("www.")
            out.add(
                PublicWebSearchResult(
                    title = title,
                    url = safeUrl,
                    domain = domain,
                    snippet = snippet,
                    sourceProvider = "DuckDuckGo"
                )
            )
        }
        return out
    }

    internal fun decodeDuckDuckGoHref(rawHref: String): String {
        val normalized = if (rawHref.startsWith("//")) "https:$rawHref" else rawHref
        val rawQuery = runCatching { URI(normalized).rawQuery }.getOrNull() ?: return normalized
        for (pair in rawQuery.split('&')) {
            val eq = pair.indexOf('=')
            if (eq > 0 && pair.substring(0, eq) == "uddg") {
                val decoded = runCatching { URLDecoder.decode(pair.substring(eq + 1), "UTF-8") }.getOrNull()
                if (!decoded.isNullOrBlank()) return decoded
            }
        }
        return normalized
    }

    internal fun parseWikipediaSearchJson(rawJson: String): List<PublicWebSearchResult> {
        val out = mutableListOf<PublicWebSearchResult>()
        val root = PureJsonParser.parseObjectOrNull(rawJson) ?: return out
        @Suppress("UNCHECKED_CAST")
        val queryObj = root["query"] as? Map<*, *> ?: return out
        val items = queryObj["search"] as? List<*> ?: return out
        for (item in items) {
            val obj = item as? Map<*, *> ?: continue
            val title = (obj["title"] as? String)?.trim().orEmpty()
            if (title.isBlank()) continue
            val slug = URLEncoder.encode(title.replace(" ", "_"), "UTF-8").replace("+", "%20")
            val url = validatePublicHttpsUrl("https://en.wikipedia.org/wiki/$slug") ?: continue
            val rawSnippet = (obj["snippet"] as? String).orEmpty()
            val cleanSnippet = Jsoup.parse(rawSnippet).text().trim()
            out.add(
                PublicWebSearchResult(
                    title = title,
                    url = url,
                    domain = "en.wikipedia.org",
                    snippet = cleanSnippet,
                    sourceProvider = "Wikipedia"
                )
            )
        }
        return out
    }

    private object PureJsonParser {
        fun parseObjectOrNull(raw: String): Map<String, Any?>? {
            return runCatching {
                val reader = Reader(raw)
                val value = reader.readValue()
                @Suppress("UNCHECKED_CAST")
                value as? Map<String, Any?>
            }.getOrNull()
        }

        private class Reader(private val src: String) {
            private var pos = 0

            fun readValue(): Any? {
                skipWhitespace()
                if (pos >= src.length) error("Unexpected EOF")
                return when (val c = src[pos]) {
                    '{' -> readObject()
                    '[' -> readArray()
                    '"' -> readString()
                    't' -> readLiteral("true", true)
                    'f' -> readLiteral("false", false)
                    'n' -> readLiteral("null", null)
                    '-', in '0'..'9' -> readNumber()
                    else -> error("Unexpected char $c")
                }
            }

            private fun readObject(): Map<String, Any?> {
                pos++ // '{'
                val map = linkedMapOf<String, Any?>()
                skipWhitespace()
                if (pos < src.length && src[pos] == '}') {
                    pos++
                    return map
                }
                while (pos < src.length) {
                    skipWhitespace()
                    val key = readString()
                    skipWhitespace()
                    if (pos >= src.length || src[pos] != ':') error("Expected ':'")
                    pos++
                    map[key] = readValue()
                    skipWhitespace()
                    if (pos >= src.length) error("Unterminated object")
                    when (src[pos]) {
                        ',' -> pos++
                        '}' -> {
                            pos++
                            return map
                        }
                        else -> error("Expected ',' or '}'")
                    }
                }
                error("Unterminated object")
            }

            private fun readArray(): List<Any?> {
                pos++ // '['
                val list = mutableListOf<Any?>()
                skipWhitespace()
                if (pos < src.length && src[pos] == ']') {
                    pos++
                    return list
                }
                while (pos < src.length) {
                    list.add(readValue())
                    skipWhitespace()
                    if (pos >= src.length) error("Unterminated array")
                    when (src[pos]) {
                        ',' -> pos++
                        ']' -> {
                            pos++
                            return list
                        }
                        else -> error("Expected ',' or ']'")
                    }
                }
                error("Unterminated array")
            }

            private fun readString(): String {
                if (pos >= src.length || src[pos] != '"') error("Expected '\"'")
                pos++
                val sb = StringBuilder()
                while (pos < src.length) {
                    val c = src[pos++]
                    when (c) {
                        '"' -> return sb.toString()
                        '\\' -> {
                            if (pos >= src.length) error("Unterminated escape")
                            when (val esc = src[pos++]) {
                                '"', '\\', '/' -> sb.append(esc)
                                'b' -> sb.append('\b')
                                'f' -> sb.append('\u000C')
                                'n' -> sb.append('\n')
                                'r' -> sb.append('\r')
                                't' -> sb.append('\t')
                                'u' -> {
                                    if (pos + 4 > src.length) error("Bad unicode escape")
                                    val hex = src.substring(pos, pos + 4)
                                    pos += 4
                                    sb.append(hex.toInt(16).toChar())
                                }
                                else -> sb.append(esc)
                            }
                        }
                        else -> sb.append(c)
                    }
                }
                error("Unterminated string")
            }

            private fun readLiteral(expected: String, value: Any?): Any? {
                if (!src.startsWith(expected, pos)) error("Expected $expected")
                pos += expected.length
                return value
            }

            private fun readNumber(): Number {
                val start = pos
                while (pos < src.length && src[pos] in "-+0123456789.eE") {
                    pos++
                }
                val token = src.substring(start, pos)
                return token.toLongOrNull() ?: token.toDouble()
            }

            private fun skipWhitespace() {
                while (pos < src.length && src[pos].isWhitespace()) {
                    pos++
                }
            }
        }
    }

    internal fun parseArxivAtom(xml: String): List<PublicWebSearchResult> {
        val out = mutableListOf<PublicWebSearchResult>()
        val doc = Jsoup.parse(xml, "", org.jsoup.parser.Parser.xmlParser())
        val entries = doc.select("entry")
        for (entry in entries) {
            val rawId = entry.selectFirst("id")?.text()?.trim().orEmpty()
            val httpsUrl = validatePublicHttpsUrl(rawId.replace("http://", "https://")) ?: continue
            val title = entry.selectFirst("title")?.text()?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
            if (title.isBlank()) continue
            val summary = entry.selectFirst("summary")?.text()?.replace(Regex("\\s+"), " ")?.trim().orEmpty().take(360)
            out.add(
                PublicWebSearchResult(
                    title = title,
                    url = httpsUrl,
                    domain = "arxiv.org",
                    snippet = summary,
                    sourceProvider = "arXiv"
                )
            )
        }
        return out
    }

    fun fetchReadablePage(rawUrl: String): PublicWebPage? {
        val (finalUrl, html) = executeGetText(rawUrl) ?: return null
        val domain = runCatching { URI(finalUrl).host.orEmpty() }.getOrDefault("").removePrefix("www.")
        val doc = Jsoup.parse(html, finalUrl)

        doc.select("script, style, noscript, nav, footer, aside, form, iframe, svg").remove()

        val title = doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: doc.title().trim().ifBlank { domain }

        val metaDesc = doc.selectFirst("meta[name=description]")?.attr("content")?.trim().orEmpty()
        val mainContainer = doc.selectFirst("article")
            ?: doc.selectFirst("main")
            ?: doc.selectFirst("#mw-content-text")
            ?: doc.body()

        val paragraphs = mainContainer
            ?.select("p, h1, h2, h3, blockquote, li")
            ?.map { it.text().replace(Regex("\\s+"), " ").trim() }
            ?.filter { it.length >= 35 }
            ?.distinct()
            .orEmpty()

        val bodyText = buildString {
            if (metaDesc.length >= 40) {
                appendLine(metaDesc)
                appendLine()
            }
            for (p in paragraphs) {
                if (length + p.length + 2 > MAX_EXCERPT_CHARS) break
                appendLine(p)
            }
        }.trim().ifBlank {
            doc.body()?.text()?.replace(Regex("\\s+"), " ")?.trim()?.take(MAX_EXCERPT_CHARS).orEmpty()
        }

        if (bodyText.length < 60) return null

        val candidateLinks = mainContainer
            ?.select("a[href]")
            ?.mapNotNull { anchor ->
                val abs = anchor.absUrl("href")
                val safe = validatePublicHttpsUrl(abs) ?: return@mapNotNull null
                if (safe == finalUrl || safe.contains("#")) return@mapNotNull null
                val low = safe.lowercase()
                if (low.endsWith(".jpg") || low.endsWith(".png") || low.endsWith(".pdf") ||
                    low.contains("login") || low.contains("signup") || low.contains("privacy")
                ) {
                    return@mapNotNull null
                }
                safe
            }
            ?.distinct()
            ?.take(6)
            .orEmpty()

        return PublicWebPage(
            url = finalUrl,
            domain = domain,
            title = title.take(180),
            excerpt = bodyText.take(MAX_EXCERPT_CHARS),
            candidateLinks = candidateLinks
        )
    }
}
