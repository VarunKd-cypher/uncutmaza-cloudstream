package com.animeidhentai

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import org.jsoup.nodes.Element

class AnimeIdHentai : MainAPI() {
    override var mainUrl              = "https://animeidhentai.com"
    override var name                 = "AnimeIdHentai"
    override val hasMainPage          = true
    override var lang                 = "en"
    override val hasQuickSearch       = false
    override val hasDownloadSupport   = true
    override val hasChromecastSupport = true
    override val supportedTypes       = setOf(TvType.NSFW)
    override val vpnStatus            = VPNStatus.None

    override val mainPage = mainPageOf(
        "${mainUrl}/browse?page=" to "Latest",
        "${mainUrl}/trending?page=" to "Trending",
        "${mainUrl}/genre/hentai-uncensored?page=" to "Uncensored",
        "${mainUrl}/genre/censored?page=" to "Censored",
        "${mainUrl}/genre/hd?page=" to "HD",
        "${mainUrl}/3d-hentai?page=" to "3D Hentai",
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val url = if (page <= 1) request.data.substringBefore("?") else "${request.data}$page"
        val document = app.get(url).document
        val home = document.select("a.card").mapNotNull { it.toSearchResult() }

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
        val href = fixUrl(this.attr("href"))
        if (href.isBlank()) return null
        val img = this.selectFirst("img.poster-img, img")
        val title = fixTitle(
            img?.attr("alt")?.ifBlank { null }
                ?: this.selectFirst(".card-title, .card-meta")?.text()
                ?: ""
        )
        if (title.isBlank()) return null
        val posterUrl = fixUrlNull(img?.attr("src"))

        return newAnimeSearchResponse(title, href, TvType.NSFW) {
            this.posterUrl = posterUrl
        }
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val document = app.get("${mainUrl}/search?q=$query").document
        return document.select("a.card").mapNotNull { it.toSearchResult() }
    }

    override suspend fun load(url: String): LoadResponse {
        val document = app.get(url).document
        val title = document.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
            ?: document.selectFirst("h1")?.text()?.trim()
            ?: "AnimeIdHentai"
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
        val document = app.get(data).document
        val iframeSrc = document.selectFirst("iframe[src*=nhplayer]")?.attr("src")?.trim()
            ?: document.selectFirst("iframe")?.attr("src")?.trim()
            ?: return false

        val nhUrl = fixUrl(iframeSrc)
        val nhDoc = app.get(nhUrl, referer = data).document
        var found = false

        nhDoc.select("div.servers li[data-id]").forEach { li ->
            val dataId = li.attr("data-id").trim()
            if (dataId.isBlank()) return@forEach
            val playerUrl = if (dataId.startsWith("http")) dataId else "https://nhplayer.com/${dataId.trimStart('/')}"
            val playerRes = app.get(playerUrl, referer = nhUrl)
            val streamUrl = Regex("""file\s*:\s*["']([^"']+\.(?:mp4|m3u8)[^"']*)["']""")
                .find(playerRes.text)?.groupValues?.get(1)
                ?: Regex("""https?://[^\s"'<>\\]+\.(?:mp4|m3u8)(?:\?[^\s"'<>\\]*)?""")
                    .find(playerRes.text)?.value

            if (!streamUrl.isNullOrBlank()) {
                found = true
                callback.invoke(
                    newExtractorLink(
                        source = this.name,
                        name = this.name,
                        url = streamUrl
                    ) {
                        this.referer = playerUrl
                        this.quality = Qualities.Unknown.value
                    }
                )
            }
        }
        return found
    }
}
