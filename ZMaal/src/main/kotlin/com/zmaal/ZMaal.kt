package com.zmaal

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import org.jsoup.nodes.Element

class ZMaal : MainAPI() {
    override var mainUrl              = "https://zmaal.net"
    override var name                 = "ZMaal"
    override val hasMainPage          = true
    override var lang                 = "hi"
    override val hasQuickSearch       = false
    override val hasDownloadSupport   = true
    override val hasChromecastSupport = true
    override val supportedTypes       = setOf(TvType.NSFW)
    override val vpnStatus            = VPNStatus.None

    override val mainPage = mainPageOf(
        "${mainUrl}/latest/page/" to "Latest",
        "${mainUrl}/ott/ullu/page/" to "ULLU",
        "${mainUrl}/ott/uncut/page/" to "Uncut",
        "${mainUrl}/ott/primeplay/page/" to "PrimePlay",
        "${mainUrl}/ott/atrangii/page/" to "Atrangii",
        "${mainUrl}/ott/jugnu/page/" to "Jugnu",
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val url = if (page <= 1) {
            request.data.removeSuffix("page/")
        } else {
            "${request.data}$page/"
        }
        val document = app.get(url).document
        val home = document.select("article.video").mapNotNull { it.toSearchResult() }

        return newHomePageResponse(
            list = HomePageList(
                name = request.name,
                list = home,
                isHorizontalImages = true
            ),
            hasNext = home.isNotEmpty()
        )
    }

    private fun Element.toSearchResult(): SearchResponse? {
        val anchor = this.selectFirst("a.link, a") ?: return null
        val href = fixUrl(anchor.attr("href"))
        if (href.isBlank()) return null
        val title = fixTitle(
            anchor.attr("title").ifBlank {
                this.selectFirst("span.rtitle")?.text() ?: ""
            }
        )
        if (title.isBlank()) return null

        val img = this.selectFirst("img")
        val rawPoster = img?.attr("data-src")?.ifBlank { img.attr("src") } ?: img?.attr("src")
        val posterUrl = fixUrlNull(rawPoster?.ifBlank { null })

        return newMovieSearchResponse(title, href, TvType.NSFW) {
            this.posterUrl = posterUrl
        }
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val searchResponse = mutableListOf<SearchResponse>()
        for (i in 1..4) {
            val document = app.get("${mainUrl}/page/$i/?s=$query").document
            val results = document.select("article.video").mapNotNull { it.toSearchResult() }
            if (results.isEmpty() || searchResponse.containsAll(results)) break
            searchResponse.addAll(results)
        }
        return searchResponse
    }

    override suspend fun load(url: String): LoadResponse {
        val document = app.get(url).document
        val title = document.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
            ?: document.selectFirst("h1")?.text()?.trim()
            ?: "ZMaal"
        val poster = fixUrlNull(document.selectFirst("meta[property=og:image]")?.attr("content"))
        val description = document.selectFirst("meta[property=og:description]")?.attr("content")?.trim()

        return newMovieLoadResponse(title, url, TvType.NSFW, url) {
            this.posterUrl = poster
            this.plot = description
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val res = app.get(data)
        val document = res.document
        val foundUrls = linkedSetOf<String>()

        document.select("video source, source[src], video[src]").forEach { el ->
            val src = el.attr("src").trim()
            if (src.isNotBlank()) foundUrls.add(fixUrl(src))
        }
        if (foundUrls.isEmpty()) {
            Regex("""https?://[^\s"'<>\\]+\.(?:mp4|m3u8)(?:\?[^\s"'<>\\]*)?""")
                .findAll(res.text)
                .forEach { foundUrls.add(it.value) }
        }

        foundUrls.forEach { streamUrl ->
            callback.invoke(
                newExtractorLink(
                    source = this.name,
                    name = this.name,
                    url = streamUrl
                ) {
                    this.referer = data
                    this.quality = Qualities.Unknown.value
                }
            )
        }
        return foundUrls.isNotEmpty()
    }
}
