package com.padi.pvzrh_atlas.ui.screens.list

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil3.compose.AsyncImage
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import com.padi.pvzrh_atlas.R
import com.padi.pvzrh_atlas.ui.anim.AnimatedNavigation
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.generated.destinations.DetailScreenDestination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator

private val ExpandedHeaderHeight = 128.dp
private val CollapsedHeaderHeight = 56.dp

@Destination<RootGraph>(style = AnimatedNavigation::class)
@Composable
fun ListScreen(
    name: String, imageUrl: String, navigator: DestinationsNavigator
) {
    val viewModel: ListViewModel = hiltViewModel()

    LaunchedEffect(Unit) {
        viewModel.getAtlasList(name)
    }

    val state by viewModel.state.collectAsState()
    val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.app_list_loading))
    val progress by animateLottieCompositionAsState(
        composition = composition,
        iterations = LottieConstants.IterateForever,
        speed = 1f,
    )

    val winterComposition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.lib_reference_winter))
    val winterProgress by animateLottieCompositionAsState(
        composition = winterComposition,
        iterations = LottieConstants.IterateForever,
        speed = 1f,
    )

    val searchText by viewModel.searchText.collectAsState()
    val gridState = rememberLazyStaggeredGridState()

    val density = LocalDensity.current
    val statusBarHeightPx = WindowInsets.statusBars.getTop(density)
    val expandedHeightPx = with(density) { ExpandedHeaderHeight.toPx() }
    val collapsedHeightPx = with(density) { CollapsedHeaderHeight.toPx() }
    val collapseRangePx = expandedHeightPx - collapsedHeightPx

    // 0 = 展开, -collapseRangePx = 折叠
    var collapseOffset by remember { mutableFloatStateOf(0f) }
    val collapseFraction = (-collapseOffset / collapseRangePx).coerceIn(0f, 1f)

    val nestedScrollConnection = remember(collapseRangePx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < 0f && collapseOffset > -collapseRangePx) {
                    val remaining = collapseOffset + collapseRangePx
                    val consume = (-available.y).coerceAtMost(remaining)
                    collapseOffset -= consume
                    return Offset(0f, -consume)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset, available: Offset, source: NestedScrollSource
            ): Offset {
                if (available.y > 0f && collapseOffset < 0f) {
                    val consume = available.y.coerceAtMost(-collapseOffset)
                    collapseOffset += consume
                    return Offset(0f, consume)
                }
                return Offset.Zero
            }
        }
    }

    // 松手后自动吸附到完全展开或完全折叠
    LaunchedEffect(gridState.isScrollInProgress) {
        if (!gridState.isScrollInProgress && collapseOffset != 0f && collapseOffset != -collapseRangePx) {
            val target = if (collapseOffset < -collapseRangePx / 2f) -collapseRangePx else 0f
            animate(
                initialValue = collapseOffset,
                targetValue = target,
                animationSpec = tween(durationMillis = 220)
            ) { value, _ ->
                collapseOffset = value
            }
        }
    }

    val headerHeight = with(density) {
        (statusBarHeightPx + expandedHeightPx + collapseOffset).toDp()
    }
    // 折叠时背景逐渐淡出并隐藏，露出页面底色
    val backgroundAlpha = 1f - collapseFraction
    val titleColor = lerp(
        start = Color.White,
        stop = MaterialTheme.colorScheme.onSurface,
        fraction = collapseFraction
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(nestedScrollConnection)
    ) {
        // 顶部模糊图片头部
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(headerHeight)
                .clipToBounds()
                .background(MaterialTheme.colorScheme.surface)
        ) {
            AsyncImage(
                model = imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = backgroundAlpha }
                    .blur(radius = 10.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = backgroundAlpha }
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.30f),
                                Color.Black.copy(alpha = 0.18f),
                                Color.Black.copy(alpha = 0.42f)
                            )
                        )
                    )
            )

            // 折叠后的单行标题
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(CollapsedHeaderHeight)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { navigator.popBackStack() }) {
                    Icon(
                        imageVector = Icons.Default.ArrowBack,
                        contentDescription = null,
                        tint = titleColor
                    )
                }
                Text(
                    text = name,
                    color = titleColor,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.alpha(collapseFraction)
                )
            }

            // 展开时的大标题
            Text(
                text = name,
                color = titleColor,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                    .alpha(1f - collapseFraction)
            )
        }

        OutlinedTextField(
            value = searchText,
            onValueChange = { newText -> viewModel.onSearchTextChanged(newText) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            label = { Text("搜索") },
            leadingIcon = {
                Icon(
                    Icons.Default.Search, contentDescription = "搜索图标"
                )
            },
            trailingIcon = {
                if (searchText.isNotEmpty()) {
                    IconButton(onClick = { viewModel.onSearchTextChanged("") }) {
                        Icon(Icons.Default.Clear, contentDescription = "清除文本")
                    }
                }
            }
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AnimatedVisibility(
                visible = state.isLoading,
                enter = fadeIn(animationSpec = tween(durationMillis = 100)),
                exit = fadeOut(animationSpec = tween(durationMillis = 50)),
            ) {
                LottieAnimation(
                    composition = composition,
                    progress = { progress },
                )
            }

            AnimatedVisibility(
                visible = state.error != null,
                enter = fadeIn(animationSpec = tween(durationMillis = 100)),
                exit = fadeOut(animationSpec = tween(durationMillis = 50)),
            ) {
                Text(
                    text = state.error ?: "Unknown Error",
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(16.dp)
                )
            }

            AnimatedVisibility(
                visible = state.list.isNotEmpty(),
                enter = fadeIn(animationSpec = tween(durationMillis = 100)),
                exit = fadeOut(animationSpec = tween(durationMillis = 50)),
                modifier = Modifier.fillMaxSize()
            ) {
                LazyVerticalStaggeredGrid(
                    state = gridState,
                    columns = StaggeredGridCells.Fixed(3),
                    contentPadding = PaddingValues(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(state.list) { item ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(2.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(
                                    alpha = 0.8f
                                )
                            ),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            onClick = {
                                navigator.navigate(DetailScreenDestination(item.jumpUrl))
                            }) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                AsyncImage(
                                    model = item.imgUrl,
                                    contentDescription = item.title,
                                    modifier = Modifier.size(70.dp)
                                )
                                HorizontalDivider(modifier = Modifier.padding(4.dp))
                                Text(item.title)
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = !state.isLoading && state.error == null && state.list.isEmpty(),
                enter = fadeIn(animationSpec = tween(durationMillis = 100)),
                exit = fadeOut(animationSpec = tween(durationMillis = 50)),
            ) {
                LottieAnimation(
                    composition = winterComposition,
                    progress = { winterProgress },
                )
            }
        }
    }
}
