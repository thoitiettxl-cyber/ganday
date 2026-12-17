package com.ganday.app

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop

private val Context.settingsStore by preferencesDataStore(name = "ganday_settings")
private val TRAVEL_MODE_KEY = stringPreferencesKey("travel_mode")

class MainActivity : ComponentActivity() {

    private val sharedText = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleShareIntent(intent)
        val store = PlaceStore(this)
        setContent {
            GanDayApp(store, sharedText.value, onSharedConsumed = { sharedText.value = null })
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShareIntent(intent)
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!text.isNullOrBlank()) sharedText.value = text
        }
    }
}

@Composable
fun GanDayApp(
    store: PlaceStore,
    sharedText: String?,
    onSharedConsumed: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val resolver = remember { PlaceResolver(context) }

    // bootstrap: migrate legacy + collect Room flow
    var places by remember { mutableStateOf<List<Place>>(emptyList()) }
    LaunchedEffect(Unit) {
        store.getAll() // triggers migration
        store.observeAll().collect { places = it }
    }

    var here by remember { mutableStateOf<LatLng?>(null) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var addState by remember { mutableStateOf<AddUiState>(AddUiState.Idle) }
    var prefillInput by remember { mutableStateOf("") }
    var duplicateConflict by remember { mutableStateOf<Pair<Place, Place>?>(null) }
    var gpsOn by remember { mutableStateOf(LocationProvider.isGpsOn(context)) }
    var detailPlace by remember { mutableStateOf<Place?>(null) }
    var deleteConfirm by remember { mutableStateOf<Place?>(null) }
    var destinationId by remember { mutableStateOf<String?>(null) }
    var listScrollReset by remember { mutableIntStateOf(0) }
    var importPreview by remember { mutableStateOf<Pair<List<Place>, String>?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    val initialMode = remember {
        runBlocking {
            runCatching {
                TravelMode.valueOf(
                    context.settingsStore.data.first()[TRAVEL_MODE_KEY] ?: "MOTORBIKE",
                )
            }.getOrDefault(TravelMode.MOTORBIKE)
        }
    }
    var travelMode by remember { mutableStateOf(initialMode) }

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context, android.Manifest.permission.ACCESS_COARSE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED

    var locationGranted by remember { mutableStateOf(hasLocationPermission()) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        locationGranted = grants.values.any { it } || hasLocationPermission()
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = PlaceStore.exportJson(places)
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    }
                }.onSuccess {
                    Toast.makeText(context, "Đã xuất ${places.size} địa điểm", Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(context, "Xuất file lỗi: ${it.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val text = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?.toString(Charsets.UTF_8)
                }.getOrNull()
                val parsed = text?.let { PlaceStore.parseImport(it) }.orEmpty()
                if (parsed.isEmpty()) {
                    Toast.makeText(context, "File không hợp lệ hoặc rỗng", Toast.LENGTH_LONG).show()
                } else {
                    val existing = store.getAll()
                    val fresh = parsed.filter { cand ->
                        Place.findDuplicateOf(cand, existing) == null
                    }
                    importPreview = fresh to "File có ${parsed.size} địa điểm — ${fresh.size} địa điểm mới (đã loại ${parsed.size - fresh.size} trùng)."
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!locationGranted) {
            permissionLauncher.launch(
                arrayOf(
                    android.Manifest.permission.ACCESS_FINE_LOCATION,
                    android.Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        }
    }

    LaunchedEffect(locationGranted) {
        if (locationGranted) {
            LocationProvider.updates(context).collect { fix ->
                if (fix != null) here = fix
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                gpsOn = LocationProvider.isGpsOn(context)
                locationGranted = hasLocationPermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun navigationIntent(place: Place): Pair<Intent, Intent> {
        val nav = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("google.navigation:q=${place.lat},${place.lon}&mode=${travelMode.apiCode}"),
        )
        val web = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.google.com/maps/dir/?api=1&destination=${place.lat},${place.lon}"),
        )
        return nav to web
    }

    fun openDirections(place: Place) {
        val (nav, web) = navigationIntent(place)
        val pm = context.packageManager
        if (nav.resolveActivity(pm) != null) {
            runCatching { context.startActivity(nav) }
        } else {
            runCatching { context.startActivity(web) }
        }
    }

    fun viewOnMaps(place: Place) {
        val label = Uri.encode(place.name)
        val geo = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("geo:${place.lat},${place.lon}?q=${place.lat},${place.lon}($label)"),
        )
        val web = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.google.com/maps/search/?api=1&query=${place.lat},${place.lon}"),
        )
        if (geo.resolveActivity(context.packageManager) != null) {
            runCatching { context.startActivity(geo) }
        } else {
            runCatching { context.startActivity(web) }
        }
    }

    fun insertPlace(place: Place) {
        if (!Place.isValidLatLon(place.lat, place.lon)) {
            addState = AddUiState.Error("Toạ độ không hợp lệ — kiểm tra lại vĩ độ/kinh độ")
            return
        }
        val dup = Place.findDuplicateOf(place, places)
        if (dup != null) {
            duplicateConflict = place to dup
        } else {
            scope.launch { store.upsert(place) }
            addState = AddUiState.Idle
            prefillInput = ""
            selectedTab = 0
            listScrollReset++
            Toast.makeText(context, "Đã lưu ${place.name}", Toast.LENGTH_SHORT).show()
        }
    }

    fun saveCurrentLocation() {
        if (!locationGranted) {
            permissionLauncher.launch(
                arrayOf(
                    android.Manifest.permission.ACCESS_FINE_LOCATION,
                    android.Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
            addState = AddUiState.Error("Cần quyền vị trí để lưu vị trí hiện tại — cấp quyền rồi bấm lại")
            return
        }
        if (!gpsOn) {
            addState = AddUiState.Error("Định vị đang tắt — bật GPS rồi bấm lại")
            return
        }
        addState = AddUiState.Locating
        scope.launch {
            val fix = LocationProvider.freshLocation(context)
            if (fix == null) {
                addState = AddUiState.Error("Chưa lấy được vị trí chính xác — thử lại ở nơi thoáng hơn hoặc nhập tay")
                return@launch
            }
            here = fix
            val reverse = withTimeoutOrNull(4_000L) { resolver.reverseGeocode(fix.lat, fix.lon) }
            val name = reverse?.first?.takeIf { it.isNotBlank() } ?: "Vị trí hiện tại"
            val place = Place(
                id = UUID.randomUUID().toString(),
                name = name,
                address = reverse?.second.orEmpty(),
                lat = fix.lat,
                lon = fix.lon,
                source = PlaceSource.CURRENT,
                fetchedAt = System.currentTimeMillis(),
                createdAt = System.currentTimeMillis(),
            )
            addState = AddUiState.Idle
            insertPlace(place)
        }
    }

    fun showConfirmation(resolved: ResolvedPlace) {
        addState = AddUiState.Confirm(
            Place(
                id = UUID.randomUUID().toString(),
                name = resolved.name,
                address = resolved.address,
                lat = resolved.lat,
                lon = resolved.lon,
                source = when {
                    resolved.sourceUrl.isNotBlank() -> PlaceSource.LINK
                    else -> PlaceSource.GEOCODER
                },
                sourceUrl = resolved.sourceUrl,
                fetchedAt = System.currentTimeMillis(),
                createdAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun locationForSearch(): LatLng? {
        here?.let { return it }
        if (!locationGranted) return null
        val quick = withTimeoutOrNull(1500L) { LocationProvider.quickLocation(context) }
        if (quick != null) here = quick
        return quick
    }

    fun search(input: String) {
        if (input.isBlank()) return
        addState = AddUiState.Searching
        scope.launch {
            val near = locationForSearch()
            when (val result = resolver.resolve(input, near)) {
                is ResolveResult.Direct -> showConfirmation(result.place)
                is ResolveResult.Candidates -> addState = AddUiState.CandidatesFound(result.places)
                is ResolveResult.Failure -> addState = AddUiState.Error(result.messageVi)
            }
        }
    }

    LaunchedEffect(sharedText) {
        val incoming = sharedText
        if (!incoming.isNullOrBlank()) {
            prefillInput = incoming
            selectedTab = 1
            addState = AddUiState.Searching
            onSharedConsumed()
            // Run outside the effect so clearing sharedText (effect restart) does not cancel an in-flight lookup.
            scope.launch {
                val near = locationForSearch()
                when (val result = resolver.resolve(incoming, near)) {
                    is ResolveResult.Direct -> showConfirmation(result.place)
                    is ResolveResult.Candidates -> addState = AddUiState.CandidatesFound(result.places)
                    is ResolveResult.Failure -> addState = AddUiState.Error(result.messageVi)
                }
            }
        }
    }

    val destination = places.firstOrNull { it.id == destinationId }

    val dark = isSystemInDarkTheme()
    MaterialTheme(colorScheme = ganDayColorScheme(dark)) {
        val backdrop = rememberLayerBackdrop()
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(backdrop),
            ) {
                MeshGradientBackground()
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    when (selectedTab) {
                        0 -> PlaceListScreen(
                            places = places,
                            here = here,
                            locationBlocked = !locationGranted,
                            gpsOff = locationGranted && !gpsOn,
                            onEnableLocation = {
                                if (!locationGranted) {
                                    permissionLauncher.launch(
                                        arrayOf(
                                            android.Manifest.permission.ACCESS_FINE_LOCATION,
                                            android.Manifest.permission.ACCESS_COARSE_LOCATION,
                                        ),
                                    )
                                } else {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS),
                                        )
                                    }
                                }
                            },
                            onOpenDetail = { detailPlace = it },
                            destination = destination,
                            onClearDestination = { destinationId = null },
                            onAddPlace = {
                                selectedTab = 1
                                addState = AddUiState.Idle
                            },
                            scrollToTopKey = listScrollReset,
                        )
                        1 -> Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                            AddPlaceScreen(
                                state = addState,
                                initialInput = prefillInput,
                                near = here,
                                onSearch = { search(it) },
                                onPickCandidate = { showConfirmation(it) },
                                onManualEntry = { name, lat, lon ->
                                    addState = AddUiState.Confirm(
                                        Place(
                                            id = UUID.randomUUID().toString(),
                                            name = name,
                                            lat = lat,
                                            lon = lon,
                                            source = PlaceSource.MANUAL,
                                            fetchedAt = System.currentTimeMillis(),
                                            createdAt = System.currentTimeMillis(),
                                        ),
                                    )
                                },
                                onUseCurrentLocation = { saveCurrentLocation() },
                                onConfirm = { place -> insertPlace(place) },
                                onCancelConfirm = { addState = AddUiState.Idle },
                                onViewOnMaps = { place -> viewOnMaps(place) },
                            )
                        }
                        else -> SettingsScreen(
                            placeCount = places.size,
                            onExport = { exportLauncher.launch("ganday-backup.json") },
                            onImport = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        )
                    }
                }
            }

            LiquidGlassNavBar(
                backdrop = backdrop,
                selectedTab = selectedTab,
                onSelectTab = { tab ->
                    selectedTab = tab
                    if (tab == 1) addState = AddUiState.Idle
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 14.dp),
            )

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 110.dp),
            )
        }

        // ----- detail sheet -----
        val currentDetail = detailPlace?.let { dp -> places.firstOrNull { it.id == dp.id } ?: dp }
        if (currentDetail != null) {
            PlaceDetailSheet(
                place = currentDetail,
                travelMode = travelMode,
                onTravelMode = { mode ->
                    travelMode = mode
                    scope.launch {
                        context.settingsStore.edit { it[TRAVEL_MODE_KEY] = mode.name }
                    }
                },
                onDirections = { openDirections(it) },
                onViewOnMaps = { viewOnMaps(it) },
                onToggleVisited = { p ->
                    val now = System.currentTimeMillis()
                    val updated = if (p.visited) {
                        p.copy(visited = false, visitedAt = null)
                    } else {
                        p.copy(visited = true, visitedAt = now)
                    }
                    scope.launch {
                        store.update(updated)
                        if (!p.visited) {
                            val result = snackbarHostState.showSnackbar(
                                message = "Đã đánh dấu đã đi",
                                actionLabel = "Hoàn tác",
                                duration = SnackbarDuration.Long,
                            )
                            if (result == SnackbarResult.ActionPerformed) {
                                store.update(p)
                            }
                        }
                    }
                },
                onSetDestination = { p ->
                    destinationId = if (destinationId == p.id) null else p.id
                    detailPlace = null
                },
                isDestination = destinationId == currentDetail.id,
                onSaveEdit = { updated ->
                    scope.launch { store.update(updated) }
                },
                onDelete = { p ->
                    deleteConfirm = p
                },
                onDismiss = { detailPlace = null },
            )
        }

        // ----- delete confirm -----
        deleteConfirm?.let { place ->
            GlassDialog(
                title = "Xoá địa điểm?",
                text = "Xoá \"${place.name}\" khỏi danh sách?",
                confirmLabel = "Xoá",
                onConfirm = {
                    scope.launch { store.deleteById(place.id) }
                    if (destinationId == place.id) destinationId = null
                    deleteConfirm = null
                    detailPlace = null
                },
                onDismiss = { deleteConfirm = null },
            )
        }

        // ----- duplicate conflict -----
        duplicateConflict?.let { (incoming, existing) ->
            GlassDialog(
                title = "Địa điểm trùng lặp?",
                text = "\"${incoming.name}\" trùng với \"${existing.name}\" đã lưu. Gộp vào chỗ cũ?",
                confirmLabel = "Gộp",
                onConfirm = {
                    scope.launch {
                        store.update(
                            existing.copy(
                                name = incoming.name.ifBlank { existing.name },
                                address = incoming.address.ifBlank { existing.address },
                                sourceUrl = incoming.sourceUrl.ifBlank { existing.sourceUrl },
                            ),
                        )
                    }
                    duplicateConflict = null
                    addState = AddUiState.Idle
                    prefillInput = ""
                    selectedTab = 0
                    Toast.makeText(context, "Đã gộp vào ${existing.name}", Toast.LENGTH_SHORT).show()
                },
                onDismiss = { duplicateConflict = null },
                dismissLabel = "Bỏ qua",
            )
        }

        // ----- import preview -----
        importPreview?.let { (fresh, message) ->
            GlassDialog(
                title = "Nhập danh sách?",
                text = "$message\nChọn Gộp để thêm vào danh sách hiện có (không ghi đè).",
                confirmLabel = "Gộp",
                onConfirm = {
                    scope.launch {
                        store.insertAllIgnore(fresh)
                        Toast.makeText(context, "Đã nhập ${fresh.size} địa điểm", Toast.LENGTH_SHORT).show()
                    }
                    importPreview = null
                },
                onDismiss = { importPreview = null },
            )
        }
    }
}
