package com.padi.pvzrh_atlas.ui.screens.detail

import android.annotation.SuppressLint
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBar
import org.json.JSONObject
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil3.compose.AsyncImage
import com.padi.pvzrh_atlas.api.service.GeneralRetrofit
import com.padi.pvzrh_atlas.ui.anim.AnimatedNavigation
import com.padi.pvzrh_atlas.utils.FileUtils
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.generated.destinations.DetailScreenDestination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Destination<RootGraph>(style = AnimatedNavigation::class)
@Composable
fun DetailScreen(
    url: String,
    navController: DestinationsNavigator
) {
    var page by remember(url) { mutableStateOf<WikiPageData?>(null) }
    var isLoading by remember(url) { mutableStateOf(true) }
    var error by remember(url) { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var showWebView by rememberSaveable(url) { mutableStateOf(false) }

    val uriHandler = LocalUriHandler.current
    val openLink: (String) -> Unit = { target ->
        if (target.startsWith("https://wiki.biligame.com/pvzrh/")) {
            navController.navigate(DetailScreenDestination(target))
        } else {
            uriHandler.openUri(target)
        }
    }

    LaunchedEffect(url, reloadKey) {
        isLoading = true
        error = null
        page = null
        showWebView = false
        runCatching {
            val html = GeneralRetrofit.instance.request(url).await().string()
            val parsed = withContext(Dispatchers.Default) { WikiPageParser.parse(html) }
            if (!parsed.useWebView && parsed.dqueryQuery != null) {
                val queryHtml = fetchDqueryResult(parsed.dqueryQuery)
                if (queryHtml != null) {
                    withContext(Dispatchers.Default) {
                        WikiPageParser.appendDqueryTable(parsed, queryHtml)
                    }
                } else {
                    parsed
                }
            } else {
                parsed
            }
        }.onSuccess { data ->
            page = data
            showWebView = data.useWebView
            if (data.isEmpty && !data.useWebView) {
                error = "该页面暂无可解析内容，可尝试在浏览器中查看"
            }
        }.onFailure { e ->
            error = e.message ?: "页面加载失败"
        }
        isLoading = false
    }

    val currentPage = page
    val topBarTitle = currentPage?.title?.takeIf { it.isNotBlank() } ?: "WIKI 百科"
    val canToggleView = currentPage != null && !currentPage.useWebView && currentPage.blocks.isNotEmpty()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                title = {
                    Text(
                        text = topBarTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    if (canToggleView) {
                        FilledTonalButton(
                            onClick = { showWebView = !showWebView },
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .height(36.dp)
                        ) {
                            Icon(
                                imageVector = if (showWebView) Icons.Default.Description
                                else Icons.Default.Public,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (showWebView) "图文" else "网页",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                isLoading && page == null -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        LoadingIndicator(modifier = Modifier.size(64.dp))
                    }
                }

                error != null && (currentPage == null ||
                    (currentPage.isEmpty && !currentPage.useWebView)) -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Text(
                                text = error ?: "页面加载失败",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            TextButton(onClick = { reloadKey++ }) {
                                Text("重新加载")
                            }
                            TextButton(onClick = { uriHandler.openUri(url) }) {
                                Text("在浏览器中打开")
                            }
                        }
                    }
                }

                showWebView || currentPage?.useWebView == true -> {
                    WikiWebView(url = url, modifier = Modifier.fillMaxSize())
                }

                else -> {
                    val data = currentPage ?: WikiPageData("WIKI")
                    val displayItems = remember(data) {
                        val result = mutableListOf<WikiDisplayItem>()
                        data.blocks.forEach { block ->
                            if (block is WikiBlock.Table &&
                                (block.rows.size > 8 || block.rows.any { row ->
                                    row.cells.any { it.imageUrl != null }
                                })
                            ) {
                                block.rows.forEach { row ->
                                    result.add(
                                        WikiDisplayItem.TableRowItem(
                                            row = row,
                                            headers = block.headers
                                        )
                                    )
                                }
                            } else {
                                result.add(WikiDisplayItem.BlockItem(block))
                            }
                        }
                        result
                    }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background),
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(count = displayItems.size) { index ->
                            when (val item = displayItems[index]) {
                                is WikiDisplayItem.BlockItem -> {
                                    WikiBlockView(
                                        block = item.block,
                                        onOpenUrl = openLink,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                is WikiDisplayItem.TableRowItem -> {
                                    WikiTableRowCard(
                                        row = item.row,
                                        headers = item.headers,
                                        onOpenUrl = openLink,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private suspend fun fetchDqueryResult(query: String): String? {
    val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.toString())
    val apiUrl = "https://wiki.biligame.com/pvzrh/api.php" +
        "?format=json&action=parse&contentmodel=wikitext&text=$encoded"
    return runCatching {
        val body = GeneralRetrofit.instance.request(apiUrl).await().string()
        JSONObject(body)
            .optJSONObject("parse")
            ?.optJSONObject("text")
            ?.optString("*")
            ?.takeIf { it.isNotBlank() }
    }.getOrNull()
}

private sealed interface WikiDisplayItem {
    data class BlockItem(val block: WikiBlock) : WikiDisplayItem
    data class TableRowItem(
        val row: WikiTableRow,
        val headers: List<String>
    ) : WikiDisplayItem
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WikiWebView(
    url: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var loading by remember(url) { mutableStateOf(true) }
    val hideScript = remember(context) {
        FileUtils.readAssetFile(context, "DetailHideElements.js").orEmpty()
    }

    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, finishedUrl: String?) {
                            super.onPageFinished(view, finishedUrl)
                            loading = false
                            if (hideScript.isNotBlank()) {
                                view?.evaluateJavascript(hideScript, null)
                            }
                        }
                    }
                    webChromeClient = WebChromeClient()
                    loadUrl(url)
                }
            },
            update = { webView ->
                if (webView.url != url) {
                    loading = true
                    webView.loadUrl(url)
                }
            }
        )
        if (loading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center
            ) {
                LoadingIndicator(modifier = Modifier.size(64.dp))
            }
        }
    }
}

@Composable
private fun WikiBlockView(
    block: WikiBlock,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    when (block) {
        is WikiBlock.Heading -> WikiHeading(block, modifier)
        is WikiBlock.Paragraph -> WikiParagraph(block, onOpenUrl, modifier)
        is WikiBlock.Bullets -> WikiBullets(block, modifier)
        is WikiBlock.Note -> WikiNote(block, modifier)
        is WikiBlock.NavChips -> WikiNavChips(block, onOpenUrl, modifier)
        is WikiBlock.LinkChips -> WikiLinkChips(block.links, onOpenUrl, modifier)
        is WikiBlock.LinkCards -> WikiLinkCards(block.links, onOpenUrl, modifier)
        is WikiBlock.Images -> WikiImages(block.urls, modifier)
        is WikiBlock.Tabs -> WikiTabs(block, onOpenUrl, modifier)
        is WikiBlock.FilterGroup -> WikiFilterGroup(block, modifier)
        is WikiBlock.Table -> WikiTable(block, onOpenUrl, modifier)
        is WikiBlock.Panel -> WikiPanel(block, onOpenUrl, modifier)
    }
}

@Composable
private fun WikiHeading(block: WikiBlock.Heading, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme
    when {
        block.level <= 2 -> {
            Row(
                modifier = modifier.padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(5.dp)
                        .height(24.dp)
                        .clip(RoundedCornerShape(50))
                        .background(color.primary)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = block.text,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = color.onSurface
                )
            }
        }

        block.level == 3 -> {
            Text(
                text = block.text,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = color.primary,
                modifier = modifier.padding(top = 4.dp)
            )
        }

        else -> {
            Text(
                text = block.text,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = color.onSurfaceVariant,
                modifier = modifier
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WikiParagraph(
    block: WikiBlock.Paragraph,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = block.text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            lineHeight = MaterialTheme.typography.bodyMedium.lineHeight * 1.15f
        )
        val links = block.links
            .filter { it.title.length in 1..24 }
            .distinctBy { it.url }
            .take(6)
        if (links.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                links.forEach { link ->
                    WikiLinkChip(link, onOpenUrl)
                }
            }
        }
    }
}

@Composable
private fun WikiLinkChip(link: WikiLink, onOpenUrl: (String) -> Unit) {
    AssistChip(
        onClick = { onOpenUrl(link.url) },
        label = {
            Text(
                text = link.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        shape = RoundedCornerShape(50)
    )
}

@Composable
private fun WikiBullets(block: WikiBlock.Bullets, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        block.items.forEach { item ->
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    modifier = Modifier
                        .padding(top = 7.dp)
                        .size(6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.primary)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = item,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun WikiNote(block: WikiBlock.Note, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
    ) {
        Text(
            text = block.text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WikiNavChips(
    block: WikiBlock.NavChips,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (block.links.isEmpty() && block.label.isBlank()) return
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (block.label.isNotBlank()) {
                Text(
                    text = block.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
            if (block.links.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    block.links.forEach { link ->
                        WikiLinkChip(link, onOpenUrl)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WikiLinkChips(
    links: List<WikiLink>,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (links.isEmpty()) return
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    ) {
        FlowRow(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            links.forEach { link ->
                WikiLinkChip(link, onOpenUrl)
            }
        }
    }
}

@Composable
private fun WikiLinkCards(
    links: List<WikiLink>,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        links.chunked(3).forEach { rowLinks ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rowLinks.forEach { link ->
                    Card(
                        onClick = { onOpenUrl(link.url) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 112.dp),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (!link.imageUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = link.imageUrl,
                                    contentDescription = link.title,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(92.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                            }
                            Text(
                                text = link.title,
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                repeat((3 - rowLinks.size).coerceAtLeast(0)) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun WikiImages(urls: List<String>, modifier: Modifier = Modifier) {
    if (urls.isEmpty()) return
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        urls.forEach { url ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
            ) {
                AsyncImage(
                    model = url,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 90.dp, max = 360.dp)
                        .padding(6.dp)
                )
            }
        }
    }
}

@Composable
private fun WikiTabs(
    block: WikiBlock.Tabs,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (block.tabs.isEmpty()) return
    var selectedIndex by rememberSaveable { mutableIntStateOf(0) }
    val safeIndex = selectedIndex.coerceIn(0, block.tabs.lastIndex)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PrimaryScrollableTabRow(
            selectedTabIndex = safeIndex,
            edgePadding = 0.dp,
            containerColor = Color.Transparent,
            divider = {}
        ) {
            block.tabs.forEachIndexed { index, tab ->
                Tab(
                    selected = index == safeIndex,
                    onClick = { selectedIndex = index },
                    text = {
                        Text(
                            text = tab.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            block.tabs[safeIndex].blocks.forEach { child ->
                WikiBlockView(
                    block = child,
                    onOpenUrl = onOpenUrl,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WikiFilterGroup(
    block: WikiBlock.FilterGroup,
    modifier: Modifier = Modifier
) {
    var expanded by rememberSaveable { mutableStateOf(true) }
    val optionCount = block.tabs.sumOf { tab -> tab.items.count { !it.isSubHeader } }
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = block.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "$optionCount 项",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "收起" else "展开",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    block.tabs.forEach { tab ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (!tab.title.isNullOrBlank()) {
                                Text(
                                    text = tab.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                tab.items.forEach { item ->
                                    if (item.isSubHeader) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.tertiaryContainer
                                        ) {
                                            Text(
                                                text = item.text,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    } else {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                                        ) {
                                            Text(
                                                text = item.text,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WikiTable(
    block: WikiBlock.Table,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (block.headers.any { it.isNotBlank() }) {
            Text(
                text = block.headers.filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
        block.rows.forEach { row ->
            WikiTableRowCard(
                row = row,
                headers = block.headers,
                onOpenUrl = onOpenUrl,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun WikiTableRowCard(
    row: WikiTableRow,
    headers: List<String>,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val clickUrl = row.links.firstOrNull()?.url
        ?: row.cells.firstNotNullOfOrNull { cell -> cell.links.firstOrNull()?.url }
    val iconCell = row.cells.firstOrNull { !it.imageUrl.isNullOrBlank() }

    if (iconCell != null) {
        val iconIndex = row.cells.indexOf(iconCell)
        val titleIndex = row.cells.indices.firstOrNull { index ->
            index != iconIndex && row.cells[index].text.isNotBlank() && row.cells[index].imageUrl == null
        } ?: iconIndex
        val titleCell = row.cells.getOrNull(titleIndex) ?: iconCell
        val versionCell = row.cells.lastOrNull()?.takeIf { cell ->
            cell !== iconCell && cell !== titleCell &&
                cell.text.matches(Regex("^[0-9]+(\\.[0-9]+)*$"))
        }
        val detailTexts = row.cells.filterIndexed { index, cell ->
            index != iconIndex && index != titleIndex && cell !== versionCell && cell.text.isNotBlank()
        }.map { it.text }

        Surface(
            modifier = modifier,
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
            onClick = { clickUrl?.let(onOpenUrl) },
            enabled = clickUrl != null
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = iconCell.imageUrl,
                    contentDescription = titleCell.text,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.8f))
                        .padding(2.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = titleCell.text.ifBlank { iconCell.text },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (clickUrl != null) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        if (versionCell != null) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.tertiaryContainer
                            ) {
                                Text(
                                    text = "v${versionCell.text}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    if (detailTexts.isNotEmpty()) {
                        Text(
                            text = detailTexts.joinToString("  ·  "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        return
    }

    val cells = row.cells.map { it.text }
    val primary = cells.firstOrNull().orEmpty()
    val rest = cells.drop(1).filter { it.isNotBlank() }
    val hasLink = clickUrl != null
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        onClick = { clickUrl?.let(onOpenUrl) },
        enabled = hasLink
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (primary.isNotBlank()) {
                Text(
                    text = primary,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (hasLink) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (hasLink) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface
                )
            }
            if (rest.isNotEmpty()) {
                Text(
                    text = rest.joinToString("  ·  "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun WikiPanel(
    block: WikiBlock.Panel,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = block.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "收起" else "展开",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (block.blocks.isEmpty()) {
                        Text(
                            text = "暂无详细内容",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        block.blocks.forEach { child ->
                            WikiBlockView(
                                block = child,
                                onOpenUrl = onOpenUrl,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}
