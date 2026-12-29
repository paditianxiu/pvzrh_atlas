package com.padi.pvzrh_atlas.ui.screens.home

import org.jsoup.Jsoup
import org.jsoup.nodes.Element

data class BannerItem(
    val title: String,
    val imageUrl: String,
    val url: String
)

data class QuickLink(
    val title: String,
    val imageUrl: String,
    val url: String
)

data class HomeSection(
    val title: String,
    val items: List<QuickLink>
)

data class HomePageData(
    val banners: List<BannerItem> = emptyList(),
    val iconRows: List<List<QuickLink>> = emptyList(),
    val sections: List<HomeSection> = emptyList()
) {
    val isEmpty: Boolean
        get() = banners.isEmpty() && iconRows.isEmpty() && sections.isEmpty()
}

object HomePageParser {
    private const val WIKI_HOST = "https://wiki.biligame.com"

    fun parse(html: String): HomePageData {
        val doc = Jsoup.parse(html)
        val root = doc.selectFirst(".mw-parser-output > .visible-xs")
            ?: doc.selectFirst(".mw-parser-output")
            ?: return HomePageData()

        fun absoluteUrl(raw: String): String {
            val value = raw.trim()
            return when {
                value.isBlank() -> ""
                value.startsWith("http://") || value.startsWith("https://") -> value
                value.startsWith("//") -> "https:$value"
                value.startsWith("/") -> "$WIKI_HOST$value"
                else -> "$WIKI_HOST/pvzrh/$value"
            }
        }

        // 优先取 srcset 中分辨率最高的图片地址
        fun imageUrl(img: Element): String {
            val srcset = img.attr("srcset")
            if (srcset.isNotBlank()) {
                val best = srcset.split(',')
                    .map { it.trim().substringBefore(' ') }
                    .lastOrNull { it.isNotBlank() }
                if (!best.isNullOrBlank()) return absoluteUrl(best)
            }
            val src = img.attr("src").ifBlank { img.attr("data-src") }
            return absoluteUrl(src)
        }

        fun Element.cleanTitle(fallback: Element? = null): String {
            return text().trim()
                .ifBlank { attr("title").trim() }
                .ifBlank {
                    fallback?.attr("alt")?.removeSuffix(".png")?.trim().orEmpty()
                }
        }

        val banners = root.selectFirst("#mySwiper")
            ?.select(".swiper-slide")
            ?.mapNotNull { slide ->
                val link = slide.selectFirst("a") ?: return@mapNotNull null
                val img = slide.selectFirst("img") ?: return@mapNotNull null
                val url = absoluteUrl(link.attr("href"))
                val image = imageUrl(img)
                if (url.isBlank() || image.isBlank()) return@mapNotNull null
                BannerItem(
                    title = link.attr("title").trim()
                        .ifBlank { img.attr("alt").removeSuffix(".png").trim() },
                    imageUrl = image,
                    url = url
                )
            }
            .orEmpty()

        val iconRows = root.select(".row")
            .filter { it.select(".icon").isNotEmpty() }
            .map { row ->
                row.select(".icon").mapNotNull { icon ->
                    val link = icon.selectFirst("a") ?: return@mapNotNull null
                    val img = icon.selectFirst("img") ?: return@mapNotNull null
                    val url = absoluteUrl(link.attr("href"))
                    val image = imageUrl(img)
                    if (url.isBlank() || image.isBlank()) return@mapNotNull null
                    val title = link.attr("title").trim()
                        .ifBlank { img.attr("alt").removeSuffix(".png").trim() }
                    QuickLink(title = title, imageUrl = image, url = url)
                }
            }
            .filter { it.isNotEmpty() }

        val sections = mutableListOf<HomeSection>()
        var currentSectionTitle = ""
        root.children().forEach { child ->
            when {
                child.tagName() == "center" -> {
                    val title = child.selectFirst("th")?.text()?.trim().orEmpty()
                    if (title.isNotEmpty()) currentSectionTitle = title
                }

                child.hasClass("bbc-n") -> {
                    val items = child.select(".BOX-AN-25").mapNotNull { box ->
                        val anchors = box.select("a")
                        val textLink = anchors.firstOrNull { it.text().isNotBlank() } ?: anchors.firstOrNull()
                        val img = box.selectFirst("img")
                        val href = textLink?.attr("href").orEmpty().ifBlank {
                            anchors.firstOrNull { it.selectFirst("img") != null }?.attr("href").orEmpty()
                        }
                        val url = absoluteUrl(href)
                        val image = img?.let { imageUrl(it) }.orEmpty()
                        if (url.isBlank() || image.isBlank()) return@mapNotNull null
                        QuickLink(
                            title = textLink?.cleanTitle(img).orEmpty()
                                .ifBlank { img?.attr("alt")?.removeSuffix(".png").orEmpty() },
                            imageUrl = image,
                            url = url
                        )
                    }
                    if (currentSectionTitle.isNotEmpty() && items.isNotEmpty()) {
                        sections.add(HomeSection(currentSectionTitle, items))
                    }
                }
            }
        }

        return HomePageData(
            banners = banners,
            iconRows = iconRows,
            sections = sections
        )
    }
}
