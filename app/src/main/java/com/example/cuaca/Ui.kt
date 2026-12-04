@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.cuaca

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.LocalDate
import java.time.format.TextStyle as DateStyle
import java.util.Locale
import kotlin.math.roundToInt

class Units(private val f: Boolean) {
    fun t(c: Double) = "${(if (f) c * 9 / 5 + 32 else c).roundToInt()}°"
}

private val idLocale: Locale = Locale.forLanguageTag("id")
private fun hourLabel(h: Hour) = "%02d.00".format(h.time.hour)

@Composable
fun CuacaApp(vm: WeatherViewModel = viewModel()) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val snack = remember { SnackbarHostState() }
    var showSearch by remember { mutableStateOf(false) }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) vm.useGps()
    }
    fun gps() {
        val ok = ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (ok) vm.useGps()
        else permLauncher.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
    }
    LaunchedEffect(Unit) { if (vm.firstRun) gps() }
    LaunchedEffect(vm.error) { vm.error?.let { snack.showSnackbar(it) } }

    val unit = Units(vm.fahrenheit)
    val isFav = vm.favorites.any { it.lat == vm.place.lat && it.lon == vm.place.lon }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            LargeTopAppBar(
                title = { Text(vm.place.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                actions = {
                    IconButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        vm.toggleFavorite()
                    }) {
                        Icon(if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Favorit")
                    }
                    IconButton(onClick = { gps() }) { Icon(Icons.Default.LocationOn, "Lokasi saya") }
                    IconButton(onClick = { showSearch = true }) { Icon(Icons.Default.Search, "Cari kota") }
                },
                scrollBehavior = scroll
            )
        }
    ) { pad ->
        PullToRefreshBox(
            isRefreshing = vm.loading,
            onRefresh = vm::refresh,
            modifier = Modifier.padding(pad).fillMaxSize()
        ) {
            val w = vm.weather
            if (w == null) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    Arrangement.Center,
                    Alignment.CenterHorizontally
                ) {
                    if (!vm.loading) {
                        Text("Data belum termuat")
                        Spacer(Modifier.height(12.dp))
                        FilledTonalButton(onClick = vm::refresh) { Text("Coba lagi") }
                    }
                }
            } else {
                val lo = w.days.minOf { it.min }
                val hi = w.days.maxOf { it.max }
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item { Hero(w, unit) }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(vm.favorites) { p ->
                                    FilterChip(
                                        selected = p.lat == vm.place.lat && p.lon == vm.place.lon,
                                        onClick = { vm.select(p) },
                                        label = { Text(p.name) }
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            SingleChoiceSegmentedButtonRow {
                                listOf("°C", "°F").forEachIndexed { i, t ->
                                    SegmentedButton(
                                        selected = (i == 1) == vm.fahrenheit,
                                        onClick = { vm.setUnit(i == 1) },
                                        shape = SegmentedButtonDefaults.itemShape(i, 2)
                                    ) { Text(t) }
                                }
                            }
                        }
                    }
                    item { HourlyCard(w.hours, unit) }
                    item { Details(w) }
                    item {
                        Card(
                            Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.extraLarge,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                        ) {
                            Column(Modifier.padding(8.dp)) {
                                Text(
                                    "7 hari ke depan",
                                    Modifier.padding(12.dp, 8.dp),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                w.days.forEach { DayRow(it, unit, lo, hi, w.now.toLocalDate()) }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSearch) SearchSheet(vm) { showSearch = false }
}

@Composable
fun Hero(w: Weather, unit: Units) {
    val (icon, label) = wmo(w.code, w.isDay)
    val today = w.days.first()
    val bob by rememberInfiniteTransition(label = "bob").animateFloat(
        initialValue = -6f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(tween(2500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bobY"
    )
    Card(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    ) {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(icon, fontSize = 88.sp, modifier = Modifier.offset(y = bob.dp))
            Text(unit.t(w.temp), style = MaterialTheme.typography.displayLarge)
            Text(label, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                "Terasa ${unit.t(w.feels)} · ↑ ${unit.t(today.max)}  ↓ ${unit.t(today.min)}",
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
fun HourlyCard(hours: List<Hour>, unit: Units) {
    var sel by remember(hours) { mutableIntStateOf(0) }
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    LaunchedEffect(sel) { listState.animateScrollToItem((sel - 1).coerceAtLeast(0)) }
    val pick = { f: Float ->
        val n = (f * (hours.size - 1)).roundToInt().coerceIn(0, hours.size - 1)
        if (n != sel) {
            sel = n
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    val line = MaterialTheme.colorScheme.primary
    val guide = MaterialTheme.colorScheme.outlineVariant
    val bg = MaterialTheme.colorScheme.surfaceContainerHigh
    val h = hours[sel]

    Card(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = bg)
    ) {
        Column(Modifier.padding(vertical = 16.dp)) {
            Text(
                "${if (sel == 0) "Sekarang" else hourLabel(h)} · ${unit.t(h.temp)} · ${wmo(h.code, true).second} · 💧${h.rain}%",
                Modifier.padding(horizontal = 20.dp),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                "Geser grafik atau pilih jam untuk melihat detail",
                Modifier.padding(horizontal = 20.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Canvas(
                Modifier.fillMaxWidth().height(120.dp).padding(horizontal = 20.dp, vertical = 8.dp)
                    .pointerInput(hours) { detectTapGestures { pick(it.x / size.width) } }
                    .pointerInput(hours) { detectHorizontalDragGestures { c, _ -> pick(c.position.x / size.width) } }
            ) {
                val lo = hours.minOf { it.temp }
                val hi = hours.maxOf { it.temp }
                val r = (hi - lo).coerceAtLeast(1.0)
                val pts = hours.mapIndexed { i, x ->
                    Offset(
                        i * size.width / (hours.size - 1),
                        size.height * (0.1f + 0.8f * (1 - ((x.temp - lo) / r).toFloat()))
                    )
                }
                val path = Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    for (i in 1 until pts.size) {
                        val a = pts[i - 1]
                        val b = pts[i]
                        val mx = (a.x + b.x) / 2
                        cubicTo(mx, a.y, mx, b.y, b.x, b.y)
                    }
                }
                drawPath(path, line, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
                val s = pts[sel]
                drawLine(guide, Offset(s.x, 0f), Offset(s.x, size.height), 2.dp.toPx())
                drawCircle(line, 9.dp.toPx(), s)
                drawCircle(bg, 4.dp.toPx(), s)
            }
            LazyRow(
                state = listState,
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(hours) { i, x ->
                    val on = i == sel
                    Surface(
                        onClick = { sel = i },
                        shape = MaterialTheme.shapes.large,
                        color = if (on) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHighest
                    ) {
                        Column(
                            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(if (i == 0) "Kini" else hourLabel(x), style = MaterialTheme.typography.labelMedium)
                            Text(wmo(x.code, x.time.hour in 6..18).first, fontSize = 24.sp)
                            Text(unit.t(x.temp), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Details(w: Weather) {
    val d = w.days.first()
    val tiles = listOf(
        Triple("💧", "Kelembapan", "${w.humidity}%"),
        Triple("💨", "Angin", "${w.wind.roundToInt()} km/j"),
        Triple("🧭", "Tekanan", "${w.pressure.roundToInt()} hPa"),
        Triple("🕶️", "Indeks UV", "${d.uv.roundToInt()}"),
        Triple("🌅", "Terbit", d.sunrise),
        Triple("🌇", "Terbenam", d.sunset)
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (e, t, v) -> Tile(e, t, v, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun Tile(emoji: String, title: String, value: String, modifier: Modifier) {
    Card(
        modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(emoji, fontSize = 28.sp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, style = MaterialTheme.typography.bodySmall)
                Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun DayRow(d: Day, unit: Units, lo: Double, hi: Double, today: LocalDate) {
    var open by remember { mutableStateOf(false) }
    val track = MaterialTheme.colorScheme.surfaceVariant
    val bar = MaterialTheme.colorScheme.tertiary
    val (icon, label) = wmo(d.code, true)
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
            .clickable { open = !open }
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .animateContentSize()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (d.date == today) "Hari ini" else d.date.dayOfWeek.getDisplayName(DateStyle.SHORT, idLocale),
                Modifier.width(72.dp),
                fontWeight = FontWeight.Medium
            )
            Text(icon, fontSize = 24.sp)
            Text("💧${d.rain}%", Modifier.padding(start = 8.dp).width(56.dp), style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.weight(1f))
            Text(unit.t(d.min), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            Canvas(Modifier.width(72.dp).height(6.dp)) {
                val a = ((d.min - lo) / (hi - lo).coerceAtLeast(1.0)).toFloat()
                val b = ((d.max - lo) / (hi - lo).coerceAtLeast(1.0)).toFloat()
                val cr = CornerRadius(size.height / 2)
                drawRoundRect(track, cornerRadius = cr)
                drawRoundRect(
                    bar,
                    topLeft = Offset(size.width * a, 0f),
                    size = Size(size.width * (b - a).coerceAtLeast(0.1f), size.height),
                    cornerRadius = cr
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(unit.t(d.max), fontWeight = FontWeight.Bold)
        }
        if (open) {
            Text(
                "$label · Terbit ${d.sunrise} · Terbenam ${d.sunset} · UV ${d.uv.roundToInt()}",
                Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun SearchSheet(vm: WeatherViewModel, onDismiss: () -> Unit) {
    var q by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { vm.search("") }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            OutlinedTextField(
                value = q,
                onValueChange = { q = it; vm.search(it) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Cari kota") },
                singleLine = true,
                shape = CircleShape,
                leadingIcon = { Icon(Icons.Default.Search, null) }
            )
            LazyColumn(Modifier.heightIn(max = 400.dp)) {
                items(vm.results) { p ->
                    ListItem(
                        headlineContent = { Text(p.name) },
                        supportingContent = { Text(p.sub) },
                        modifier = Modifier.clickable { vm.select(p); onDismiss() },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )
                }
            }
        }
    }
}
