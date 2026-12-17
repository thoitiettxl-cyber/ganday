package com.ganday.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import java.util.Locale
import kotlinx.coroutines.launch

// ---------- shared glass-look pieces ----------

@Composable
fun glassSurfaceColor(): Color =
    if (isSystemInDarkTheme()) Color.Black.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.74f)

/**
 * Fully opaque surface for bottom sheets and dialogs. They live in their own
 * window, so the activity-window [top.yukonga.miuix.kmp.blur.Backdrop] cannot
 * sample the page behind them; an opaque fill is the reliable fix.
 */
@Composable
fun opaqueSurfaceColor(): Color =
    if (isSystemInDarkTheme()) Color(0xFF141A2E) else Color(0xFFF4F6FD)

@Composable
fun glassBorderColor(): Color =
    if (isSystemInDarkTheme()) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.6f)

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(24.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val base = modifier
        .clip(shape)
        .background(glassSurfaceColor())
        .border(1.dp, glassBorderColor(), shape)
    Box(
        modifier = if (onClick != null) base.clickable(onClick = onClick) else base,
    ) {
        content()
    }
}

@Composable
fun GlassDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissLabel: String? = "Huỷ",
) {
    Dialog(onDismissRequest = onDismiss) {
        val shape = RoundedCornerShape(28.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(opaqueSurfaceColor())
                .border(1.dp, glassBorderColor(), shape),
        ) {
            Column(Modifier.padding(24.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                )
                Spacer(Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (dismissLabel != null) {
                        TextButton(onClick = onDismiss) { Text(dismissLabel) }
                        Spacer(Modifier.width(8.dp))
                    }
                    Button(onClick = onConfirm) { Text(confirmLabel) }
                }
            }
        }
    }
}

// ---------- list screen ----------

@Composable
fun PlaceListScreen(
    places: List<Place>,
    here: LatLng?,
    locationBlocked: Boolean,
    gpsOff: Boolean,
    onEnableLocation: () -> Unit,
    onOpenDetail: (Place) -> Unit,
    destination: Place?,
    onClearDestination: () -> Unit,
    onAddPlace: () -> Unit = {},
    scrollToTopKey: Int = 0,
) {
    var directionFilter by remember { mutableStateOf<Direction8?>(null) }
    var categoryFilter by remember { mutableStateOf<PlaceCategory?>(null) }
    // "Đã đi" is hidden by default; the user can show visited places explicitly.
    var hideVisited by remember { mutableStateOf(true) }
    var corridorMode by remember { mutableStateOf(false) }
    var corridorWidthKm by remember { mutableStateOf(Corridor.DEFAULT_WIDTH_KM) }
    var excludedStopIds by remember(destination?.id) { mutableStateOf(emptySet<String>()) }
    var filtersCollapsed by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val onSurface = MaterialTheme.colorScheme.onSurface

    val corridorAvailable = destination != null && here != null
    val corridorActive = corridorMode && corridorAvailable

    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        val collapsed = listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 32
        if (filtersCollapsed != collapsed) filtersCollapsed = collapsed
    }

    var handledScrollKey by remember { mutableStateOf(0) }
    var baselinePlaceCount by remember { mutableStateOf(places.size) }
    LaunchedEffect(scrollToTopKey, places.size) {
        val keyChanged = scrollToTopKey != handledScrollKey
        val grewAfterKey = handledScrollKey > 0 && places.size > baselinePlaceCount
        if (keyChanged || grewAfterKey) {
            handledScrollKey = scrollToTopKey
            baselinePlaceCount = places.size
            listState.scrollToItem(0)
            filtersCollapsed = false
        } else {
            baselinePlaceCount = places.size
        }
    }

    if (showHelp) {
        GlassDialog(
            title = "Cách dùng",
            text = "• Gần Đây: danh sách xếp theo khoảng cách từ chỗ bạn đứng; chạm thẻ để xem chi tiết.\n" +
                "• Hướng (Bắc, Đông…): lọc các điểm cùng một hướng để đi một lèo.\n" +
                "• Cùng tuyến: mở một địa điểm → Đặt làm đích → bật Cùng tuyến để lọc quán dọc đường. Bỏ tích điểm không muốn ghé.\n" +
                "• Đã đi: điểm đã đi được ẩn mặc định; bấm “Hiện điểm đã đi” để xem lại.\n" +
                "• Thêm: dán link Google Maps, gõ tên quán, nhập toạ độ tay hoặc bấm “Gửi vị trí hiện tại của bạn” để lưu ngay chỗ đang đứng.",
            confirmLabel = "Đã hiểu",
            onConfirm = { showHelp = false },
            onDismiss = { showHelp = false },
            dismissLabel = null,
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Gần Đây",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = onSurface,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { showHelp = true }) {
                Icon(
                    Icons.AutoMirrored.Filled.HelpOutline,
                    contentDescription = "Cách dùng",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }

        if (locationBlocked) {
            HintBanner(
                text = "Chưa có quyền vị trí — bật quyền để sắp xếp theo khoảng cách",
                actionLabel = "Bật quyền",
                onAction = onEnableLocation,
            )
        } else if (gpsOff) {
            HintBanner(
                text = "GPS đang tắt — bật vị trí để xem khoảng cách",
                actionLabel = "Mở cài đặt",
                onAction = onEnableLocation,
            )
        } else if (here == null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    "Đang lấy vị trí của bạn…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = onSurface.copy(alpha = 0.75f),
                )
            }
        }

        if (!filtersCollapsed) {
            // Each chip group is a single horizontally scrollable row.
            FilterChipRow(
                categoryFilter = categoryFilter,
                onCategory = { categoryFilter = if (categoryFilter == it) null else it },
                hideVisited = hideVisited,
                onToggleHideVisited = { hideVisited = !hideVisited },
                corridorMode = corridorMode,
                onToggleCorridor = { corridorMode = !corridorMode },
            )
            if (corridorMode && !corridorAvailable) {
                Text(
                    "Cùng tuyến cần vị trí hiện tại và một đích: mở một địa điểm rồi chọn “Đặt làm đích”.",
                    style = MaterialTheme.typography.bodySmall,
                    color = onSurface.copy(alpha = 0.85f),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
                )
            }
            if (corridorActive) {
                CorridorHeader(
                    destination = destination,
                    here = here,
                    widthKm = corridorWidthKm,
                    onWidthChange = { corridorWidthKm = it },
                    onClearDestination = onClearDestination,
                )
            } else {
                DirectionChips(
                    selected = directionFilter,
                    onSelect = { directionFilter = it },
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 0.dp, bottom = 0.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val summary = buildList {
                    if (categoryFilter != null) add(categoryFilter!!.labelVi)
                    if (corridorActive) add("Cùng tuyến")
                    else if (directionFilter != null) add(directionFilter!!.labelVi)
                    if (!hideVisited) add("Có điểm đã đi")
                }.joinToString(" · ").ifEmpty { "Bộ lọc" }
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelMedium,
                    color = onSurface.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = {
                    scope.launch {
                        listState.scrollToItem(0)
                        filtersCollapsed = false
                    }
                }) { Text("Hiện bộ lọc") }
            }
        }

        if (!corridorActive && destination != null && here != null) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Đích: ${destination.name}",
                        style = MaterialTheme.typography.bodySmall,
                        color = onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { corridorMode = true }) { Text("Bật Cùng tuyến") }
                }
            }
        }

        val base = remember(places, categoryFilter, hideVisited) {
            places
                .filter { categoryFilter == null || it.category == categoryFilter }
                .filter { !(hideVisited && it.visited) }
        }

        if (corridorActive) {
            val dest = destination
            val start = here
            val points = remember(base, start, dest, corridorWidthKm) {
                Corridor.filter(base, start, dest, corridorWidthKm * 1000.0)
            }
            CorridorList(
                points = points,
                destination = dest,
                here = start,
                widthKm = corridorWidthKm,
                excludedIds = excludedStopIds,
                onToggleStop = { id ->
                    excludedStopIds =
                        if (id in excludedStopIds) excludedStopIds - id else excludedStopIds + id
                },
                onOpenDetail = onOpenDetail,
                listState = listState,
            )
        } else {
            val sorted = remember(base, here, directionFilter) {
                filterAndSort(computeDistances(base, here), directionFilter)
            }
            when {
                places.isEmpty() -> EmptyState(onAddPlace = onAddPlace)
                sorted.isEmpty() -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (places.isNotEmpty() && hideVisited) {
                            "Không có điểm nào khớp bộ lọc.\nBấm “Hiện điểm đã đi” hoặc “Tất cả” để xem thêm."
                        } else {
                            "Không có địa điểm nào khớp bộ lọc"
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = onSurface.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                }
                else -> LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 150.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(sorted, key = { it.place.id }) { item ->
                        PlaceCard(
                            item = item,
                            onOpen = { onOpenDetail(item.place) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CorridorHeader(
    destination: Place,
    here: LatLng,
    widthKm: Float,
    onWidthChange: (Float) -> Unit,
    onClearDestination: () -> Unit,
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val dMeters = remember(here, destination) {
        Geo.haversineMeters(here.lat, here.lon, destination.lat, destination.lon)
    }
    val effectiveW = remember(dMeters, widthKm) {
        Corridor.effectiveWidthMetersForKm(dMeters, widthKm)
    }
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(start = 14.dp, end = 8.dp, top = 0.dp, bottom = 2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Đích: ${destination.name}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onClearDestination) { Text("Bỏ đích") }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Lệch tối đa ${Geo.formatDistance(effectiveW)} mỗi bên",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "Tối đa ${String.format(Locale.US, "%.1f", widthKm)} km",
                    style = MaterialTheme.typography.bodySmall,
                    color = onSurface.copy(alpha = 0.85f),
                )
            }
            Slider(
                value = widthKm,
                onValueChange = onWidthChange,
                valueRange = Corridor.MIN_SLIDER_KM..Corridor.MAX_SLIDER_KM,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun CorridorList(
    points: List<CorridorPoint>,
    destination: Place,
    here: LatLng,
    widthKm: Float,
    excludedIds: Set<String>,
    onToggleStop: (String) -> Unit,
    onOpenDetail: (Place) -> Unit,
    listState: LazyListState,
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val selectedPoints = remember(points, excludedIds) {
        points.filter { it.place.id !in excludedIds }
    }
    val totalM = remember(selectedPoints, here, destination) {
        Corridor.totalPathMeters(here, selectedPoints, destination)
    }
    val directM = remember(here, destination) {
        Geo.haversineMeters(here.lat, here.lon, destination.lat, destination.lon)
    }
    val effectiveW = remember(here, destination, widthKm) {
        Corridor.effectiveWidthMetersForKm(
            Geo.haversineMeters(here.lat, here.lon, destination.lat, destination.lon),
            widthKm,
        )
    }
    Column {
        Text(
            "Tổng quãng đường: ${Geo.formatDistance(totalM)} (thêm ${Geo.formatDistance((totalM - directM).coerceAtLeast(0.0))} so với đi thẳng) · chọn ${selectedPoints.size}/${points.size} điểm",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 150.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (points.isEmpty()) {
                item(key = "empty_corridor") {
                    Text(
                        "Không có điểm nào lệch tối đa ${Geo.formatDistance(effectiveW)} quanh tuyến này.\nTăng thanh trượt hoặc chọn đích khác để xem thêm.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = onSurface.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 24.dp),
                    )
                }
            } else {
                items(points, key = { it.place.id }) { pt ->
                    CorridorCard(
                        pt = pt,
                        selected = pt.place.id !in excludedIds,
                        onToggle = { onToggleStop(pt.place.id) },
                        onOpen = { onOpenDetail(pt.place) },
                    )
                }
            }
            item(key = "destination_${destination.id}") {
                DestinationCard(destination = destination, onOpen = { onOpenDetail(destination) })
            }
        }
    }
}

@Composable
private fun CorridorCard(
    pt: CorridorPoint,
    selected: Boolean,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = 4.dp, end = 16.dp, top = 0.dp, bottom = 0.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = selected,
                onCheckedChange = { onToggle() },
                modifier = Modifier.semantics {
                    contentDescription =
                        if (selected) "Bỏ chọn ${pt.place.name}" else "Chọn ${pt.place.name}"
                },
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onOpen)
                    .padding(vertical = 8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = pt.place.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(6.dp))
                    CategoryBadge(pt.place)
                }
                Text(
                    text = "Dọc tuyến ${Geo.formatDistance(pt.alongM)} · lệch ngang ${Geo.formatDistance(kotlin.math.abs(pt.acrossM))}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun DestinationCard(destination: Place, onOpen: () -> Unit) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    GlassCard(onClick = onOpen, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Filled.LocationOn,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "ĐÍCH",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    destination.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (destination.address.isNotBlank()) {
                    Text(
                        destination.address,
                        style = MaterialTheme.typography.bodySmall,
                        color = onSurface.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterChipRow(
    categoryFilter: PlaceCategory?,
    onCategory: (PlaceCategory) -> Unit,
    hideVisited: Boolean,
    onToggleHideVisited: () -> Unit,
    corridorMode: Boolean,
    onToggleCorridor: () -> Unit,
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlaceCategory.entries.forEach { cat ->
            SmallChip(
                label = cat.labelVi,
                selected = categoryFilter == cat,
                onClick = { onCategory(cat) },
                onSurface = onSurface,
            )
        }
        SmallChip(
            label = if (hideVisited) "Hiện điểm đã đi" else "Ẩn điểm đã đi",
            selected = !hideVisited,
            onClick = onToggleHideVisited,
            onSurface = onSurface,
        )
        SmallChip(
            label = "Cùng tuyến",
            selected = corridorMode,
            onClick = onToggleCorridor,
            onSurface = onSurface,
        )
    }
}

@Composable
private fun SmallChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    onSurface: Color,
) {
    val shape = RoundedCornerShape(16.dp)
    val bg = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
    } else {
        glassSurfaceColor()
    }
    val fg = if (selected) MaterialTheme.colorScheme.primary else onSurface.copy(alpha = 0.9f)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(bg)
            .border(
                1.dp,
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f) else glassBorderColor(),
                shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = fg)
    }
}

@Composable
private fun HintBanner(text: String, actionLabel: String, onAction: () -> Unit) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(18.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Filled.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onAction) {
                Text(actionLabel, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun DirectionChips(selected: Direction8?, onSelect: (Direction8?) -> Unit) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DirectionChip(
            label = "Tất cả",
            selected = selected == null,
            onClick = { onSelect(null) },
            onSurface = onSurface,
        )
        Direction8.entries.forEach { dir ->
            DirectionChip(
                label = dir.labelVi,
                selected = selected == dir,
                onClick = { onSelect(if (selected == dir) null else dir) },
                onSurface = onSurface,
            )
        }
    }
}

@Composable
private fun DirectionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    onSurface: Color,
) {
    val shape = RoundedCornerShape(20.dp)
    val bg = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
    } else {
        glassSurfaceColor()
    }
    val fg = if (selected) MaterialTheme.colorScheme.primary else onSurface.copy(alpha = 0.9f)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(bg)
            .border(
                1.dp,
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f) else glassBorderColor(),
                shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = fg)
    }
}

@Composable
private fun EmptyState(onAddPlace: () -> Unit) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 24.dp),
        ) {
            Icon(
                Icons.Filled.LocationOn,
                contentDescription = null,
                modifier = Modifier.size(56.dp),
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Chưa có địa điểm nào.\nLưu quán hoặc chỗ muốn đến để bắt đầu.",
                style = MaterialTheme.typography.bodyLarge,
                color = onSurface.copy(alpha = 0.9f),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = onAddPlace) { Text("Thêm địa điểm đầu tiên") }
        }
    }
}

@Composable
private fun CategoryBadge(place: Place) {
    val shape = RoundedCornerShape(8.dp)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .clip(shape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            Text(
                place.category.labelVi,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        if (place.visited) {
            Spacer(Modifier.width(4.dp))
            Icon(
                Icons.Filled.Check,
                contentDescription = "Đã đi",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun PlaceCard(
    item: PlaceWithDistance,
    onOpen: () -> Unit,
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val direction = item.bearingDeg?.let { Direction8.of(it) }
    val dim = if (item.place.visited) 0.6f else 1f
    GlassCard(onClick = onOpen, modifier = Modifier.fillMaxWidth().alpha(dim)) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (item.bearingDeg != null) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = direction?.let { "Hướng ${it.labelVi}" },
                    modifier = Modifier
                        .size(28.dp)
                        .rotate((item.bearingDeg - 90.0).toFloat()),
                    tint = MaterialTheme.colorScheme.primary,
                )
            } else {
                Icon(
                    Icons.Filled.LocationOn,
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                    tint = onSurface.copy(alpha = 0.4f),
                )
            }
            Spacer(Modifier.size(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.place.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(6.dp))
                    CategoryBadge(item.place)
                }
                if (item.place.address.isNotBlank()) {
                    Text(
                        text = item.place.address,
                        style = MaterialTheme.typography.bodySmall,
                        color = onSurface.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = when {
                        item.distanceM == null -> "—"
                        direction != null -> "${Geo.formatDistance(item.distanceM)} · ${direction.labelVi}"
                        else -> Geo.formatDistance(item.distanceM)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

// ---------- add screen ----------

sealed interface AddUiState {
    data object Idle : AddUiState
    data object Searching : AddUiState
    data object Locating : AddUiState
    data class CandidatesFound(val candidates: List<ResolvedPlace>) : AddUiState
    data class Confirm(val place: Place) : AddUiState
    data class Error(val messageVi: String) : AddUiState
}

@Composable
fun AddPlaceScreen(
    state: AddUiState,
    initialInput: String,
    near: LatLng? = null,
    onSearch: (String) -> Unit,
    onPickCandidate: (ResolvedPlace) -> Unit,
    onManualEntry: (name: String, lat: Double, lon: Double) -> Unit,
    onUseCurrentLocation: () -> Unit,
    onConfirm: (Place) -> Unit,
    onCancelConfirm: () -> Unit,
    onViewOnMaps: (Place) -> Unit,
) {
    var input by remember(initialInput) { mutableStateOf(initialInput) }
    var manualMode by remember { mutableStateOf(false) }
    val onSurface = MaterialTheme.colorScheme.onSurface

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
    ) {
        Text(
            text = "Thêm địa điểm",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = onSurface,
            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
        )

        if (state is AddUiState.Confirm) {
            Spacer(Modifier.height(4.dp))
            ConfirmPlaceForm(
                place = state.place,
                onConfirm = onConfirm,
                onCancel = onCancelConfirm,
                onViewOnMaps = onViewOnMaps,
            )
            return@Column
        }

        Text(
            text = "Dán link Google Maps, chia sẻ link vào app, gõ tên quán, gửi vị trí hiện tại hoặc nhập toạ độ tay.",
            style = MaterialTheme.typography.bodyMedium,
            color = onSurface.copy(alpha = 0.85f),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (near != null) {
                "Đang ưu tiên kết quả gần vị trí GPS của bạn (trong 50 km, tự mở rộng nếu không có)."
            } else {
                "Chưa có vị trí GPS — tên trùng ở nơi khác có thể hiện trước. Bật định vị để tìm gần bạn."
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (near != null) MaterialTheme.colorScheme.primary else onSurface.copy(alpha = 0.75f),
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("VD: Phở Hòa Pasteur, Chè Mười — hoặc dán link Google Maps") },
            singleLine = false,
            maxLines = 3,
            colors = glassTextFieldColors(),
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = { onSearch(input) },
                enabled = input.isNotBlank() && state !is AddUiState.Searching && state !is AddUiState.Locating,
                modifier = Modifier.weight(1f),
            ) {
                Text("Tìm địa điểm")
            }
            Button(
                onClick = { manualMode = !manualMode },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                    contentColor = MaterialTheme.colorScheme.primary,
                ),
            ) {
                Text(if (manualMode) "Ẩn nhập tay" else "Nhập tay")
            }
        }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = onUseCurrentLocation,
            enabled = state !is AddUiState.Searching && state !is AddUiState.Locating,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                contentColor = MaterialTheme.colorScheme.primary,
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(
                Icons.Filled.LocationOn,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text("Gửi vị trí hiện tại của bạn")
        }
        Text(
            text = "Lấy GPS độ chính xác cao tại chỗ rồi lưu ngay vào danh sách.",
            style = MaterialTheme.typography.bodySmall,
            color = onSurface.copy(alpha = 0.75f),
            modifier = Modifier.padding(top = 4.dp),
        )
        Spacer(Modifier.height(12.dp))

        if (manualMode) {
            ManualEntry(onContinue = onManualEntry)
            Spacer(Modifier.height(12.dp))
        }

        when (state) {
            is AddUiState.Searching -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp))
                    Spacer(Modifier.size(10.dp))
                    Text("Đang tìm…", color = onSurface)
                }
            }
            is AddUiState.Locating -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp))
                    Spacer(Modifier.size(10.dp))
                    Text("Đang lấy vị trí chính xác…", color = onSurface)
                }
            }
            is AddUiState.Error -> {
                GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                    Text(
                        text = state.messageVi,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
            is AddUiState.CandidatesFound -> {
                Text(
                    text = "Chọn đúng địa điểm (bạn sẽ xem lại và xác nhận trước khi lưu):",
                    style = MaterialTheme.typography.titleSmall,
                    color = onSurface,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.candidates.forEach { candidate ->
                        GlassCard(
                            onClick = { onPickCandidate(candidate) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                        ) {
                            Column(Modifier.padding(14.dp)) {
                                Text(
                                    candidate.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = onSurface,
                                )
                                if (candidate.address.isNotBlank()) {
                                    Text(
                                        candidate.address,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        color = onSurface.copy(alpha = 0.75f),
                                    )
                                }
                                if (near != null) {
                                    val distance = Geo.haversineMeters(
                                        near.lat,
                                        near.lon,
                                        candidate.lat,
                                        candidate.lon,
                                    )
                                    Text(
                                        text = "Cách bạn ${Geo.formatDistance(distance)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            is AddUiState.Idle, is AddUiState.Confirm -> Unit
        }
    }
}

@Composable
private fun ConfirmPlaceForm(
    place: Place,
    onConfirm: (Place) -> Unit,
    onCancel: () -> Unit,
    onViewOnMaps: (Place) -> Unit,
) {
    var name by remember(place.id) { mutableStateOf(place.name) }
    var address by remember(place.id) { mutableStateOf(place.address) }
    val onSurface = MaterialTheme.colorScheme.onSurface
    GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(
                "Xác nhận địa điểm",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Kiểm tra tên, địa chỉ và toạ độ trước khi lưu.",
                style = MaterialTheme.typography.bodySmall,
                color = onSurface.copy(alpha = 0.85f),
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Tên địa điểm (bắt buộc)") },
                singleLine = true,
                isError = name.isBlank(),
                colors = glassTextFieldColors(),
            )
            if (name.isBlank()) {
                Text(
                    "Tên địa điểm là bắt buộc",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Địa chỉ") },
                colors = glassTextFieldColors(),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "Toạ độ: ${String.format(Locale.US, "%.6f, %.6f", place.lat, place.lon)}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = onSurface,
            )
            Text(
                "Nguồn: ${place.source.labelVi}",
                style = MaterialTheme.typography.bodySmall,
                color = onSurface.copy(alpha = 0.85f),
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    onViewOnMaps(
                        place.copy(name = name.trim().ifBlank { place.name }, address = address.trim()),
                    )
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                    contentColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Xem trên Maps") }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton(onClick = onCancel) { Text("Huỷ") }
                Button(
                    onClick = { onConfirm(place.copy(name = name.trim(), address = address.trim())) },
                    enabled = name.isNotBlank(),
                    modifier = Modifier.weight(1f),
                ) { Text("Lưu địa điểm") }
            }
        }
    }
}

@Composable
private fun ManualEntry(onContinue: (name: String, lat: Double, lon: Double) -> Unit) {
    var name by remember { mutableStateOf("") }
    var latText by remember { mutableStateOf("") }
    var lonText by remember { mutableStateOf("") }
    val onSurface = MaterialTheme.colorScheme.onSurface
    val lat = Place.parseCoordinateText(latText)
    val lon = Place.parseCoordinateText(lonText)
    val valid = name.isNotBlank() && lat != null && lon != null &&
        lat in -90.0..90.0 && lon in -180.0..180.0

    val latError = when {
        latText.isBlank() -> null
        lat == null -> "Vĩ độ phải là số"
        lat !in -90.0..90.0 -> "Vĩ độ phải nằm trong -90 đến 90"
        else -> null
    }
    val lonError = when {
        lonText.isBlank() -> null
        lon == null -> "Kinh độ phải là số"
        lon !in -180.0..180.0 -> "Kinh độ phải nằm trong -180 đến 180"
        else -> null
    }
    val errorColor = MaterialTheme.colorScheme.error

    GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(
                "Nhập tay toạ độ",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Dùng dấu chấm hoặc dấu phẩy cho số thập phân (vd: 10,77 và 106,70).",
                style = MaterialTheme.typography.bodySmall,
                color = onSurface.copy(alpha = 0.85f),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Tên địa điểm (bắt buộc)") },
                singleLine = true,
                isError = name.isBlank() && (latText.isNotBlank() || lonText.isNotBlank()),
                colors = glassTextFieldColors(),
            )
            if (name.isBlank() && (latText.isNotBlank() || lonText.isNotBlank())) {
                Text(
                    "Tên địa điểm là bắt buộc",
                    color = errorColor,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    OutlinedTextField(
                        value = latText,
                        onValueChange = { latText = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Vĩ độ") },
                        placeholder = { Text("vd 10,77") },
                        singleLine = true,
                        isError = latError != null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = glassTextFieldColors(),
                    )
                    if (latError != null) {
                        Text(
                            latError,
                            color = errorColor,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    OutlinedTextField(
                        value = lonText,
                        onValueChange = { lonText = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Kinh độ") },
                        placeholder = { Text("vd 106,70") },
                        singleLine = true,
                        isError = lonError != null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = glassTextFieldColors(),
                    )
                    if (lonError != null) {
                        Text(
                            lonError,
                            color = errorColor,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { onContinue(name.trim(), lat!!, lon!!) },
                enabled = valid,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Tiếp tục: xem lại và xác nhận") }
        }
    }
}

@Composable
private fun glassTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = glassBorderColor(),
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
)

// ---------- settings screen ----------

@Composable
fun SettingsScreen(
    placeCount: Int,
    onExport: () -> Unit,
    onImport: () -> Unit,
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Text(
            text = "Cài đặt",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = onSurface,
            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
        )
        GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    "Cách dùng nhanh",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = onSurface,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "1. Tab Thêm: dán link Google Maps, gõ tên quán, nhập toạ độ tay; hoặc bấm “Gửi vị trí hiện tại của bạn” để lấy GPS chính xác và lưu ngay.\n" +
                        "2. Tab Gần Đây: danh sách xếp theo khoảng cách từ chỗ bạn đứng; chạm thẻ để xem chi tiết hoặc chỉ đường.\n" +
                        "3. Cùng tuyến: mở một địa điểm → Đặt làm đích → bật Cùng tuyến để lọc quán dọc đường, bỏ tích điểm không muốn ghé.\n" +
                        "4. Hướng (Bắc, Đông…): lọc các điểm cùng một hướng để đi một lèo.\n" +
                        "5. Đã đi: điểm đã đi được ẩn mặc định; bấm “Hiện điểm đã đi” để xem lại.",
                    style = MaterialTheme.typography.bodySmall,
                    color = onSurface.copy(alpha = 0.9f),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    "Sao lưu & khôi phục",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Hiện có $placeCount địa điểm. Xuất ra file JSON để sao lưu, nhập lại có xem trước và chống trùng.",
                    style = MaterialTheme.typography.bodySmall,
                    color = onSurface.copy(alpha = 0.8f),
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = onExport, modifier = Modifier.weight(1f)) {
                        Text("Xuất JSON")
                    }
                    Button(
                        onClick = onImport,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                            contentColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier.weight(1f),
                    ) { Text("Nhập JSON") }
                }
            }
        }
        Spacer(Modifier.height(120.dp))
    }
}
