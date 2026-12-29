package com.padi.pvzrh_atlas.ui.screens.detail

import org.jsoup.Jsoup
import org.jsoup.nodes.Element

data class WikiLink(
    val title: String,
    val url: String,
    val imageUrl: String? = null
)

data class WikiTab(
    val title: String,
    val blocks: List<WikiBlock>
)

data class WikiTableCell(
    val text: String,
    val imageUrl: String? = null,
    val links: List<WikiLink> = emptyList()
)

data class WikiTableRow(
    val cells: List<WikiTableCell>,
    val links: List<WikiLink> = emptyList()
)

data class WikiFilterItem(
    val text: String,
    val isSubHeader: Boolean = false
)

data class WikiFilterTab(
    val title: String?,
    val items: List<WikiFilterItem>
)

sealed interface WikiBlock {
    data class Heading(val level: Int, val text: String) : WikiBlock
    data class Paragraph(
        val text: String,
        val links: List<WikiLink> = emptyList()
    ) : WikiBlock

    data class Bullets(val items: List<String>) : WikiBlock
    data class Note(val text: String) : WikiBlock
    data class NavChips(val label: String, val links: List<WikiLink>) : WikiBlock
    data class LinkChips(val links: List<WikiLink>) : WikiBlock
    data class LinkCards(val links: List<WikiLink>) : WikiBlock
    data class Images(val urls: List<String>) : WikiBlock
    data class Tabs(val tabs: List<WikiTab>) : WikiBlock
    data class FilterGroup(
        val title: String,
        val tabs: List<WikiFilterTab>
    ) : WikiBlock

    data class Table(
        val headers: List<String>,
        val rows: List<WikiTableRow>
    ) : WikiBlock

    data class Panel(
        val title: String,
        val blocks: List<WikiBlock>
    ) : WikiBlock
}

data class WikiPageData(
    val title: String,
    val blocks: List<WikiBlock> = emptyList(),
    val useWebView: Boolean = false,
    val dqueryQuery: String? = null
) {
    val isEmpty: Boolean get() = blocks.isEmpty()
}

object WikiPageParser {
    private const val WIKI_HOST = "https://wiki.biligame.com"

    fun parse(html: String): WikiPageData {
        val doc = Jsoup.parse(html)
        val title = doc.selectFirst("#firstHeading")
            ?.text()?.trim().orEmpty()
            .ifBlank {
                doc.selectFirst(".mw-page-title-main")?.text()?.trim().orEmpty()
            }
            .ifBlank { "WIKI" }
        val content = doc.selectFirst(".mw-parser-output")
            ?: return WikiPageData(title, useWebView = true)

        // 旧版 CardSelect 动态表由前端生成，静态页面只有表头没有数据行时使用 WebView 渲染
        val cardSelectTable = content.selectFirst("#CardSelectTr")
        if (cardSelectTable != null) {
            val hasDataRows = directRows(cardSelectTable).any { row ->
                row.children().any { it.tagName().equals("td", ignoreCase = true) }
            }
            if (!hasDataRows) {
                return WikiPageData(title, useWebView = true)
            }
        }

        val dqueryQuery = buildDqueryQuery(doc)
        val blocks = parseChildren(content, 0).filterNot { block ->
            when (block) {
                is WikiBlock.NavChips -> true
                is WikiBlock.FilterGroup -> true
                is WikiBlock.Note -> block.text.contains("请上下滑动列表") ||
                    block.text.contains("请上下滑动")
                is WikiBlock.Panel -> block.title.contains("筛选教学") ||
                    block.title.contains("如果不知道如何筛选")
                else -> false
            }
        }
        val tooTextHeavy = blocks.any { it is WikiBlock.Paragraph && it.text.length > 1800 } ||
            blocks.sumOf { block ->
                if (block is WikiBlock.Paragraph) block.text.length else 0
            } > 9000
        val noRenderableContent = blocks.isEmpty() && dqueryQuery == null
        if (noRenderableContent || tooTextHeavy) {
            return WikiPageData(title, useWebView = true)
        }
        return WikiPageData(title, blocks, dqueryQuery = dqueryQuery)
    }

    fun appendDqueryTable(page: WikiPageData, queryHtml: String): WikiPageData {
        val doc = Jsoup.parse(queryHtml)
        val tables = doc.select("table.wikitable").ifEmpty { doc.select("table") }
        val parsedTables = tables.mapNotNull { parseTable(it) }
        if (parsedTables.isEmpty()) return page
        val headers = parsedTables.firstOrNull { it.headers.any { h -> h.isNotBlank() } }
            ?.headers ?: emptyList()
        val rows = parsedTables.flatMap { it.rows }
        return page.copy(blocks = page.blocks + WikiBlock.Table(headers, rows))
    }

    private fun buildDqueryQuery(doc: org.jsoup.nodes.Document): String? {
        val queryProperty = doc.selectFirst("#queryProperty")?.text()?.trim().orEmpty()
        val queryTemplate = doc.selectFirst("#queryTemplate")?.text()?.trim().orEmpty()
        if (queryProperty.isBlank() || queryTemplate.isBlank()) return null
        val defaultSearch = doc.selectFirst("#defaultSearch")?.text()?.trim().orEmpty()
        if (defaultSearch !in setOf("查询", "true", "1")) return null

        val categoryConditions = mutableListOf<String>()
        doc.select("[data-type=Category]").forEach { group ->
            group.select(".active, .DQselectd, input").forEach { el ->
                val value = when {
                    el.hasClass("active") ->
                        el.attr("data-conditions").ifBlank { el.text().trim() }
                    el.hasClass("DQselectd") -> {
                        val text = el.text().trim()
                        if (text == "全部") "" else el.attr("data-conditions").ifBlank { text }
                    }
                    else -> el.attr("data-conditions").ifBlank {
                        if (el.tagName() == "input") el.attr("value") else el.text().trim()
                    }
                }
                if (value.isNotBlank()) categoryConditions.add("[[分类:$value]]")
            }
        }

        val properties = LinkedHashMap<String, MutableList<String>>()
        doc.select("[data-type=Property]").forEach { group ->
            group.select(".active, .DQselectd, input").forEach { el ->
                val key = el.attr("data-property")
                    .ifBlank { group.attr("data-property") }
                    .ifBlank { el.parent()?.attr("data-property").orEmpty() }
                var value = when {
                    el.hasClass("active") ->
                        el.attr("data-conditions").ifBlank { el.text().trim() }
                    el.hasClass("DQselectd") -> {
                        val text = el.text().trim()
                        if (text == "全部") "" else el.attr("data-conditions").ifBlank { text }
                    }
                    el.tagName() == "input" ->
                        el.attr("value").ifBlank { el.attr("data-conditions") }.trim()
                    else -> el.attr("data-conditions").ifBlank { el.text().trim() }
                }
                if (key.isNotBlank() && value.isNotBlank()) {
                    if (el.tagName() == "input") value = "~*$value*"
                    properties.getOrPut(key) { mutableListOf() }.add(value)
                }
            }
        }

        val propertyQuery = queryProperty.split("、")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .joinToString("") { "|?$it" }
        val conditions = categoryConditions.joinToString("") +
            properties.entries.joinToString("") { (key, values) ->
                "[[$key::${values.joinToString("||")}]]"
            }
        if (conditions.isBlank()) return null

        val sort = doc.selectFirst("[data-type=sort] .DQselectd")?.text()?.trim().orEmpty()
        val orderText = doc.selectFirst("[data-type=order] .DQselectd")?.text()?.trim().orEmpty()
        val order = orderText
            .replace("降序", "desc")
            .replace("升序", "asc")
            .replace("随机", "rand")
        val limit = doc.selectFirst("[data-type=limit] .DQselectd")
            ?.text()?.trim().orEmpty().ifBlank { "100" }

        val params = "|template=$queryTemplate|sort=$sort|order=$order|limit=$limit" +
            "|offset=0|headers=hide|searchlabel=|format=template|link=none"
        return "{{#ask:$conditions$propertyQuery$params}}"
    }

    private fun parseChildren(container: Element, depth: Int): List<WikiBlock> {
        if (depth > 9) return emptyList()
        val result = mutableListOf<WikiBlock>()
        container.children().forEach { child ->
            result.addAll(parseNode(child, depth))
        }
        return result
    }

    private fun parseNode(element: Element, depth: Int): List<WikiBlock> {
        val tag = element.tagName().lowercase()
        val classes = element.classNames()

        if (tag in setOf("script", "style", "link", "noscript", "template")) return emptyList()
        if (element.selectFirst(".bread-edit") != null) return emptyList()
        if (classes.any { it in setOf("toc", "navbox", "catlinks", "mw-editsection", "printfooter") }) return emptyList()
        if (classes.any { it == "table-brown" || it.startsWith("navbox") }) return emptyList()
        if (tag == "hr") return emptyList()

        when (tag) {
            "h1", "h2", "h3", "h4", "h5", "h6" -> {
                val text = cleanText(element)
                if (text.isBlank()) return emptyList()
                val level = tag.substring(1).toIntOrNull() ?: 2
                return listOf(WikiBlock.Heading(level, text))
            }

            "p" -> {
                val cleaned = cleanClone(element)
                val text = cleaned.text().trim()
                val links = collectLinks(cleaned)
                val images = meaningfulImages(cleaned)
                val blocks = mutableListOf<WikiBlock>()
                if (text.isNotBlank() && !text.contains("ResourceLoader")) {
                    blocks.add(WikiBlock.Paragraph(text, links.take(6)))
                }
                if (images.isNotEmpty()) {
                    blocks.add(WikiBlock.Images(images))
                }
                if (blocks.isNotEmpty()) return blocks
            }

            "ul", "ol" -> {
                val items = element.children()
                    .filter { it.tagName().equals("li", ignoreCase = true) }
                    .map { cleanText(it) }
                    .filter { it.isNotBlank() }
                if (items.isNotEmpty()) {
                    return listOf(WikiBlock.Bullets(items.take(40)))
                }
            }

            "table" -> {
                if (element.selectFirst(".DQbtn") != null) {
                    val filterGroups = parseDqFilterTable(element)
                    if (filterGroups.isNotEmpty()) return filterGroups
                }
                if (element.selectFirst(".cardSelectOption, .cardSelectSubOption") != null) {
                    val filterGroups = parseFilterTable(element)
                    if (filterGroups.isNotEmpty()) return filterGroups
                }
                val table = parseTable(element)
                if (table != null) return listOf(table)
                return emptyList()
            }

            "center" -> {
                val text = cleanText(element)
                if (text.isNotBlank() && !isNoiseText(text) && text.length <= 600) {
                    return listOf(WikiBlock.Note(text))
                }
                return emptyList()
            }

            "img" -> {
                val url = imageUrl(element)
                return if (url.isNotBlank()) listOf(WikiBlock.Images(listOf(url))) else emptyList()
            }
        }

        // Bilibili wiki 自定义组件
        if (classes.contains("map-dh")) {
            val label = element.selectFirst(".map-dh-left")?.text()?.trim().orEmpty()
            val right = element.selectFirst(".map-dh-right") ?: element
            val links = collectLinks(right)
            if (label.isNotBlank() || links.isNotEmpty()) {
                return listOf(WikiBlock.NavChips(label, links))
            }
        }

        if (classes.contains("main-line-wrap")) {
            val result = mutableListOf<WikiBlock>()
            element.children().forEach { child ->
                if (child.classNames().contains("resp-tabs")) {
                    result.addAll(parseTabs(child, depth))
                } else {
                    result.addAll(parseNode(child, depth))
                }
            }
            if (result.isNotEmpty()) return result
        }

        if (classes.contains("resp-tabs")) {
            return parseTabs(element, depth)
        }

        if (classes.contains("panel-group") || classes.contains("panel")) {
            val panels = if (classes.contains("panel")) listOf(element) else element.select(".panel")
            val result = mutableListOf<WikiBlock>()
            panels.forEach { panel ->
                val title = panel.selectFirst(".panel-heading, .panel-title")
                    ?.let { cleanText(it) }?.trim().orEmpty()
                val body = panel.selectFirst(".panel-body, .panel-collapse") ?: panel
                val bodyBlocks = parseChildren(body, depth + 1)
                    .filterNot { it is WikiBlock.Paragraph && it.text.isBlank() }
                if (title.isNotBlank() || bodyBlocks.isNotEmpty()) {
                    result.add(WikiBlock.Panel(title.ifBlank { "详情" }, bodyBlocks))
                }
            }
            if (result.isNotEmpty()) return result
        }

        if (classes.contains("row")) {
            val icons = element.select(".icon")
            if (icons.isNotEmpty()) {
                val links = icons.mapNotNull { icon ->
                    val link = icon.selectFirst("a[href]") ?: return@mapNotNull null
                    val img = icon.selectFirst("img")
                    val href = link.attr("href").trim()
                    if (href.isBlank() || href.startsWith("#") || href.startsWith("javascript:")) {
                        return@mapNotNull null
                    }
                    val title = link.attr("title").trim()
                        .ifBlank { link.text().trim() }
                        .ifBlank { img?.attr("alt")?.removeSuffix(".png")?.trim().orEmpty() }
                    if (title.isBlank()) return@mapNotNull null
                    WikiLink(
                        title = title,
                        url = absoluteUrl(href),
                        imageUrl = img?.let { imageUrl(it) }?.takeIf { it.isNotBlank() }
                    )
                }.distinctBy { it.url to it.title }
                if (links.isNotEmpty()) {
                    return listOf(WikiBlock.LinkCards(links.take(48)))
                }
            }
            val links = collectLinks(element)
            if (links.isNotEmpty()) {
                return listOf(WikiBlock.LinkChips(links.take(40)))
            }
            val text = cleanText(element)
            if (text.isNotBlank() && !isNoiseText(text)) {
                return listOf(WikiBlock.Paragraph(text))
            }
            return emptyList()
        }

        // 其他容器：继续递归子节点
        if (element.children().isNotEmpty()) {
            val nested = parseChildren(element, depth + 1)
            if (nested.isNotEmpty()) return nested
        }

        if (element.children().isEmpty()) {
            val text = cleanText(element)
            if (text.length in 2..600 && !isNoiseText(text)) {
                return listOf(WikiBlock.Paragraph(text))
            }
        }
        return emptyList()
    }

    private fun parseTabs(element: Element, depth: Int): List<WikiBlock> {
        val titles = element.select(".resp-tabs-list li, .resp-tabs-list .tab-panel")
            .map { it.text().trim() }
            .filter { it.isNotBlank() }
        val panels = element.select(".resp-tabs-container > .resp-tab-content")
        if (titles.isEmpty() || panels.isEmpty()) {
            return parseChildren(element, depth + 1)
        }
        val tabs = panels.mapIndexed { index, panel ->
            WikiTab(
                title = titles.getOrElse(index) { "选项 ${index + 1}" },
                blocks = parseChildren(panel, depth + 1)
            )
        }
        val result = mutableListOf<WikiBlock>()
        if (tabs.any { it.blocks.isNotEmpty() }) {
            result.add(WikiBlock.Tabs(tabs))
        }
        // resp-tabs 同级的其他内容
        element.children()
            .filterNot {
                it.classNames().contains("resp-tabs-list") ||
                    it.classNames().contains("resp-tabs-container")
            }
            .forEach { extra ->
                result.addAll(parseNode(extra, depth))
            }
        return result
    }

    private fun parseDqFilterTable(table: Element): List<WikiBlock> {
        val blocks = mutableListOf<WikiBlock>()
        directRows(table).forEach { row ->
            val title = row.children()
                .firstOrNull { it.tagName().equals("th", ignoreCase = true) }
                ?.let { cleanText(it) }
                .orEmpty()
            if (title.isBlank()) return@forEach
            val options = row.select(".DQbtn .btn[data-conditions]")
                .filterNot { it.classNames().contains("hide") || it.classNames().contains("btn-text") }
                .mapNotNull { button ->
                    cleanText(button).takeIf { it.isNotBlank() }
                }
                .distinct()
                .take(120)
            if (options.isNotEmpty()) {
                blocks.add(
                    WikiBlock.FilterGroup(
                        title = title,
                        tabs = listOf(
                            WikiFilterTab(
                                title = null,
                                items = options.map { WikiFilterItem(it) }
                            )
                        )
                    )
                )
            }
        }
        return blocks
    }

    private fun parseFilterTable(table: Element): List<WikiBlock> {
        val blocks = mutableListOf<WikiBlock>()
        directRows(table).forEach { row ->
            val title = row.children()
                .firstOrNull { it.tagName().equals("th", ignoreCase = true) }
                ?.let { cleanText(it) }
                .orEmpty()
                .ifBlank { "筛选项" }
            val td = row.children()
                .firstOrNull { it.tagName().equals("td", ignoreCase = true) }
                ?: return@forEach
            if (td.selectFirst(".cardSelectOption, .cardSelectSubOption") == null) return@forEach

            val tabs = mutableListOf<WikiFilterTab>()
            val tabContainer = td.selectFirst(".resp-tabs")
            if (tabContainer != null) {
                val tabTitles = tabContainer.select(".resp-tabs-list li").map { cleanText(it) }
                val panels = tabContainer.select(".resp-tabs-container > .resp-tab-content")
                panels.forEachIndexed { index, panel ->
                    val items = parseFilterItems(panel)
                    if (items.isNotEmpty()) {
                        tabs.add(WikiFilterTab(tabTitles.getOrNull(index), items))
                    }
                }
            } else {
                val items = parseFilterItems(td)
                if (items.isNotEmpty()) {
                    tabs.add(WikiFilterTab(null, items))
                }
            }
            if (tabs.isNotEmpty()) {
                blocks.add(WikiBlock.FilterGroup(title, tabs))
            }
        }
        return blocks
    }

    private fun parseFilterItems(container: Element): List<WikiFilterItem> {
        return container.select("li.cardSelectSubOption, li.cardSelectOption")
            .mapNotNull { li ->
                val text = cleanText(li)
                if (text.isBlank()) return@mapNotNull null
                WikiFilterItem(
                    text = text,
                    isSubHeader = li.hasClass("cardSelectSubOption")
                )
            }
            .distinctBy { it.text to it.isSubHeader }
            .take(120)
    }

    private fun parseTable(table: Element): WikiBlock.Table? {
        val classes = table.classNames()
        if (classes.any { it == "table-brown" || it == "navbox" || it.contains("navbox") }) return null
        val fullText = table.text()
        if (fullText.contains("WIKI导览") || fullText.contains("ResourceLoader")) return null

        val rows = directRows(table)
        if (rows.isEmpty()) return null

        val headerCells = rows.first().children().filter {
            it.tagName().equals("th", ignoreCase = true) || it.tagName().equals("td", ignoreCase = true)
        }
        val firstRowAllTh = headerCells.isNotEmpty() && headerCells.all {
            it.tagName().equals("th", ignoreCase = true)
        }
        val headers = if (firstRowAllTh) headerCells.map { cleanText(it) } else emptyList()
        val dataRows = if (firstRowAllTh) rows.drop(1) else rows

        val parsedRows = dataRows.mapNotNull { row ->
            val cellElements = row.children().filter {
                it.tagName().equals("td", ignoreCase = true) || it.tagName().equals("th", ignoreCase = true)
            }
            if (cellElements.isEmpty()) return@mapNotNull null
            val cells = cellElements.map { cell ->
                val img = cell.selectFirst("img")
                val image = img?.let { imageUrl(it) }?.takeIf { it.isNotBlank() }
                val text = cleanText(cell).ifBlank {
                    img?.attr("alt").orEmpty().removeSuffix(".png").trim()
                }
                WikiTableCell(
                    text = text,
                    imageUrl = image,
                    links = collectLinks(cell).take(6)
                )
            }
            val links = collectLinks(row)
            val hasContent = cells.any { it.text.isNotBlank() || it.imageUrl != null } || links.isNotEmpty()
            if (!hasContent) return@mapNotNull null
            WikiTableRow(cells, links.take(4))
        }.take(400)

        if (parsedRows.isEmpty()) return null
        return WikiBlock.Table(headers, parsedRows)
    }

    private fun directRows(table: Element): List<Element> {
        val rows = mutableListOf<Element>()
        val bodies = table.children().filter { it.tagName().equals("tbody", ignoreCase = true) }
        if (bodies.isNotEmpty()) {
            bodies.forEach { body ->
                body.children()
                    .filter { it.tagName().equals("tr", ignoreCase = true) }
                    .forEach { rows.add(it) }
            }
        } else {
            table.children()
                .filter { it.tagName().equals("tr", ignoreCase = true) }
                .forEach { rows.add(it) }
        }
        return rows
    }

    private fun collectLinks(element: Element): List<WikiLink> {
        return element.select("a[href]").mapNotNull { link ->
            val href = link.attr("href").trim()
            if (href.isBlank() || href.startsWith("#") || href.startsWith("javascript:")) {
                return@mapNotNull null
            }
            if (href.contains("action=edit") || href.contains("redlink=1")) return@mapNotNull null
            val img = link.selectFirst("img")
            val title = link.text().trim()
                .ifBlank { link.attr("title").trim() }
                .ifBlank { img?.attr("alt")?.removeSuffix(".png")?.trim().orEmpty() }
                .removeSuffix("（页面不存在）")
                .trim()
            if (title.isBlank() || title == "编辑" || title.startsWith("编辑 ")) {
                return@mapNotNull null
            }
            WikiLink(
                title = title,
                url = absoluteUrl(href),
                imageUrl = img?.let { imageUrl(it) }?.takeIf { it.isNotBlank() }
            )
        }.distinctBy { it.url to it.title }.take(40)
    }

    private fun meaningfulImages(element: Element): List<String> {
        return element.select("img").mapNotNull { img ->
            val width = img.attr("width").toIntOrNull()
            val height = img.attr("height").toIntOrNull()
            val large = (width == null && height == null) ||
                (width ?: 0) >= 80 || (height ?: 0) >= 80
            if (!large) return@mapNotNull null
            imageUrl(img).takeIf { it.isNotBlank() }
        }.distinct().take(6)
    }

    private fun cleanClone(element: Element): Element {
        val clone = element.clone()
        clone.select(".mw-editsection, sup.reference, style, script, .noprint").remove()
        return clone
    }

    private fun cleanText(element: Element): String {
        return cleanClone(element).text().trim()
    }

    private fun isNoiseText(text: String): Boolean {
        return text.contains("ResourceLoader") ||
            text.contains("距离最后一次编辑") ||
            text.contains("请注意内容时效性") ||
            text.contains("展开/折叠")
    }

    private fun absoluteUrl(raw: String): String {
        val value = raw.trim()
        return when {
            value.isBlank() -> ""
            value.startsWith("http://") || value.startsWith("https://") -> value
            value.startsWith("//") -> "https:$value"
            value.startsWith("/") -> "$WIKI_HOST$value"
            else -> "$WIKI_HOST/pvzrh/$value"
        }
    }

    private fun imageUrl(img: Element): String {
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
}
