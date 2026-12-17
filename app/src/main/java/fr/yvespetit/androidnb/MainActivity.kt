package fr.yvespetit.androidnb

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.input.PasswordVisualTransformation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import fr.yvespetit.androidnb.nb.NbConnection
import fr.yvespetit.androidnb.nb.NbProtocol
import java.util.Locale

/**
 * Holds the connection across Activity recreations (rotation, dark mode,
 * language...): a recreated Activity gets the same NbConnection back, so the
 * stream and the LNB (13 V) go on. Cleared only when the app is really
 * closed, which is then a STOP: radio given back and LNB to 18 V.
 */
class ConnectionHolder : ViewModel() {
    val connection = NbConnection()

    override fun onCleared() {
        connection.disconnect(releaseBoard = true)
    }
}

class MainActivity : ComponentActivity() {
    private val connection by lazy { ViewModelProvider(this)[ConnectionHolder::class.java].connection }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                // Edge to edge (Android 15+): keep the content clear of the status bar.
                Surface(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.safeDrawingPadding()) { MainScreen(connection) }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Listening session: keep the screen on. In the background or screen
        // off, reception goes on through ListenService (started at START).
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onStop() {
        // Reception goes on in the background (ListenService); only the
        // transmission is cut, as it can no longer be released from the
        // screen (Android also cuts the microphone there).
        connection.pttOff()
        super.onStop()
    }

    override fun onDestroy() {
        // A rotation recreates the Activity without finishing it: the
        // connection (ConnectionHolder) and the service then go on.
        if (isFinishing && !isChangingConfigurations) ListenService.set(this, false)
        super.onDestroy()
    }
}

private data class FilterPreset(val label: String, val low: Int, val high: Int)

private val filters = listOf(
    FilterPreset("1,8 k", 400, 2200),
    FilterPreset("2,4 k", 300, 2700),
    FilterPreset("2,7 k", 200, 2900),
    FilterPreset("3,2 k", 100, 3300),
)
private val agcModes = listOf("Off" to 0, "Lent" to 2, "Moyen" to 3, "Rapide" to 4)
private val nrModes = listOf("Off" to 0, "NR1" to 1, "NR2" to 2)
private val bitrates = listOf(8000, 12000, 16000, 24000)
private val buffers = listOf(4, 6, 10, 15)  // packets of 20 ms
private val steps = listOf(10L, 100L, 1000L, 10000L)
private val spans = listOf(520_000 to "Bande", 100_000 to "100 k", 25_000 to "25 k", 6_000 to "6 k")
private fun formatSpan(hz: Int) =
    if (hz >= 10_000) "${hz / 1000} k" else String.format(Locale.FRANCE, "%.1f k", hz / 1000.0)

private const val MIN_SPAN_HZ = 3_000  // narrowest pinch zoom
private val waterfallRates = listOf(0, 4, 8, 12)  // lines per second, 0 = off
/** Share of the band view for the spectrum, in %; the waterfall gets the rest. */
private val spectrumShares = listOf(30, 40, 50, 60)
/** Height of the spectrum trace in dB (65: the default, everything fits; 20: weak signals stand out). */
private val spectrumRanges = listOf(20, 30, 45, 65)

private val ritRange = -3000f..3000f

@Composable
private fun MainScreen(c: NbConnection) {
    // The board address is remembered between launches.
    val prefs = LocalContext.current.getSharedPreferences("nb", android.content.Context.MODE_PRIVATE)
    var host by rememberSaveable { mutableStateOf(prefs.getString("host", "192.168.1.125")!!) }
    var port by rememberSaveable { mutableStateOf(prefs.getString("port", "8073")!!) }
    var dial by rememberSaveable { mutableLongStateOf(10_489_900_000L) }
    var step by rememberSaveable { mutableLongStateOf(100L) }
    var rit by rememberSaveable { mutableIntStateOf(0) }
    var bufferPackets by rememberSaveable { mutableIntStateOf(6) }
    var span by rememberSaveable { mutableIntStateOf(spans[0].first) }
    var waterfallRate by rememberSaveable { mutableIntStateOf(8) }
    var spectrumShare by remember { mutableIntStateOf(prefs.getInt("spectrum_share", 30)) }
    var spectrumRange by remember { mutableIntStateOf(prefs.getInt("spectrum_range_db", 65)) }
    var viewCenter by rememberSaveable { mutableLongStateOf(0L) }  // 0: band centre
    var bandWidthPx by remember { mutableIntStateOf(0) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // Screen lock: on the home screen only the PTT (and the lock) answer
    // touches. Not kept across launches.
    var locked by rememberSaveable { mutableStateOf(false) }
    // Level shown as S9 by the S-meter (nbd's level is relative).
    var smeterS9 by remember { mutableStateOf(prefs.getFloat("smeter_s9_db", SMeterScale.DEFAULT_S9_DB.toFloat()).toDouble()) }

    // Android 17 blocks sockets to the local network (the board) until the
    // user grants "Local network".
    val context = LocalContext.current
    var permissionError by rememberSaveable { mutableStateOf<String?>(null) }
    fun localNetworkGranted() = Build.VERSION.SDK_INT < 37 ||
        context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED
    // Board setup: START installs or updates QO-100 NB on the board by
    // itself (ssh, Tezuka's default root password unless another one was
    // accepted before) when this APK's version has not been put there yet,
    // or when the board answers MQTT without any NB mode (SD card wiped).
    val installer = remember { fr.yvespetit.androidnb.nb.BoardInstaller(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var installing by remember { mutableStateOf(false) }
    var setupMessage by remember { mutableStateOf<String?>(null) }
    var autoTried by remember { mutableStateOf(false) }
    // Newer APK on GitHub (seen at the last START): offered in a banner.
    var newerApp by remember { mutableStateOf(installer.newerApp()) }
    // Android 13+: the "Réception en cours" notification of ListenService
    // needs this; asked once, at the first START (reception works without).
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    fun askNotificationsOnce() {
        if (Build.VERSION.SDK_INT < 33 || prefs.getBoolean("notif_asked", false)) return
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        prefs.edit().putBoolean("notif_asked", true).apply()
        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    fun connectNow() {
        prefs.edit().putString("host", host).putString("port", port).apply()
        c.connect(host, port.toIntOrNull() ?: 8073)
    }
    fun installThenConnect() {
        installing = true
        setupMessage = "Installation de QO-100 NB sur la carte…"
        val target = host
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { installer.install(target, installer.password()) { line -> scope.launch { setupMessage = line } } }
            }
            installing = false
            setupMessage = result.exceptionOrNull()?.let { e ->
                "Installation sur la carte impossible : ${e.message} Mot de passe root : Réglages réception, « Installer sur la carte »."
            }
            connectNow()
        }
    }
    fun start() {
        askNotificationsOnce()
        permissionError = null
        setupMessage = null
        val target = host
        installing = true
        setupMessage = "Vérification de la carte…"
        scope.launch {
            val update = withContext(Dispatchers.IO) { runCatching { installer.needsUpdate(target) }.getOrDefault(false) }
            installing = false
            setupMessage = null
            newerApp = installer.newerApp()
            if (update) installThenConnect() else connectNow()
        }
    }
    LaunchedEffect(c.mqttUp, c.boardMode, installing) {
        if (!c.mqttUp || c.boardMode != null || installing || autoTried || !installer.available()) return@LaunchedEffect
        delay(5000)  // state/nb/mode is retained: it arrives at once when nbctl runs
        if (c.mqttUp && c.boardMode == null && !installing) {
            autoTried = true
            c.disconnect()
            installThenConnect()
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            start()
        } else {
            permissionError = "Android refuse l'accès au réseau local : autorise « Réseau local » pour QO-100 NB " +
                "dans les réglages de l'appli, sinon la carte reste injoignable en Wi-Fi."
        }
    }
    fun listen() {
        if (localNetworkGranted()) {
            start()
        } else {
            permissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        }
    }

    val status = c.status
    val hello = c.hello
    val connected = c.link == NbConnection.Link.CONNECTED
    // Background reception: the service runs from START to STOP.
    val listening = c.link != NbConnection.Link.DISCONNECTED
    LaunchedEffect(listening) { ListenService.set(context, listening) }
    val minHz = hello?.minFreqHz ?: Qo100.DOWNLINK_LOW_HZ
    val maxHz = hello?.maxFreqHz ?: Qo100.DOWNLINK_HIGH_HZ

    fun tuneTo(hz: Long) {
        dial = hz.coerceIn(minHz, maxHz)
        c.tune(dial)
    }
    fun setRit(hz: Int) {
        rit = hz
        c.setRit(hz)
    }

    // Transmit side settings that live across both tabs.
    var arduino by rememberSaveable { mutableStateOf(prefs.getBoolean("arduino", false)) }
    c.arduinoPresent = arduino
    // TX gain chosen in the app, put back on the board at START and at each PTT.
    LaunchedEffect(Unit) { if (prefs.contains("tx_gain_db")) c.wantedTxGainDb = prefs.getInt("tx_gain_db", -10) }
    var muteTx by rememberSaveable { mutableStateOf(prefs.getBoolean("mute_rx_tx", false)) }
    LaunchedEffect(muteTx) { c.muteRxOnTx = muteTx }
    var tune by remember { mutableStateOf(false) }
    var calibrating by remember { mutableStateOf(false) }
    var calibMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(c.txCal) { c.txCal?.let { prefs.edit().putInt("tx_cal", it.hz).apply() } }

    // On (re)connection, nbd keeps its own settings: push ours.
    LaunchedEffect(connected, hello) {
        if (connected && hello != null) {
            c.setPrefillPackets(bufferPackets)
            c.setNr(prefs.getInt("nr", 0))
            if (prefs.contains("beacon_hz")) c.setBeacon(prefs.getLong("beacon_hz", Qo100.PSK_BEACON_HZ))
            if (prefs.contains("rx_gain_db")) c.setRxGain(prefs.getInt("rx_gain_db", -1).takeIf { it >= 0 })
            // nbd starts again with its defaults after an idle exit: the
            // receive filter, the AGC and the audio bitrate chosen in the app
            // are ours.
            if (prefs.contains("filter_low_hz") && prefs.contains("filter_high_hz")) {
                c.setFilter(prefs.getInt("filter_low_hz", 200), prefs.getInt("filter_high_hz", 2800))
            }
            if (prefs.contains("agc")) c.setAgc(prefs.getInt("agc", 3))
            if (prefs.contains("bitrate")) c.setBitrate(prefs.getInt("bitrate", 16000))
            tuneTo(dial)
            c.setRit(rit)
            if (hello.tx) {
                c.setTxCal(prefs.getInt("tx_cal", 0))
                c.setMicGain(prefs.getInt("mic_gain_db", 0))
                c.setCompressor(prefs.getBoolean("comp", false))
                c.setTxEq(prefs.getInt("eq_bass", 0), prefs.getInt("eq_treble", 0))
            }
        }
    }

    // One-button TX calibration: tune carrier on the air, measure it, stop.
    LaunchedEffect(calibrating) {
        if (!calibrating) return@LaunchedEffect
        val before = c.txCal
        calibMessage = "Calibration : émission de la porteuse…"
        tune = true
        c.setTune(true)
        if (c.ptt == NbConnection.Ptt.OFF) c.pttOn()
        val result = withTimeoutOrNull(20_000) {
            snapshotFlow { c.ptt == NbConnection.Ptt.ON && c.tx?.tune == true }.first { it }
            delay(1500)
            calibMessage = "Calibration : mesure…"
            c.calibrateTx()
            snapshotFlow { c.txCal }.first { it != null && it !== before }
        }
        c.pttOff()
        tune = false
        c.setTune(false)
        calibMessage = if (result == null) "Calibration échouée : porteuse non reçue (voir le gain TX et la balise)." else null
        calibrating = false
    }

    // Band view follows the receive passband when it nears an edge.
    val filterLow = status?.filterLowHz ?: 200
    val filterHigh = status?.filterHighHz ?: 2800
    LaunchedEffect(dial, rit, span, filterLow, filterHigh, hello) {
        val centre = hello?.centerHz ?: return@LaunchedEffect
        val mid = dial + rit + (filterLow + filterHigh) / 2
        viewCenter = when {
            span >= spans[0].first -> centre
            viewCenter == 0L || kotlin.math.abs(mid - viewCenter) > span * 0.3 -> mid
            else -> viewCenter
        }
    }
    LaunchedEffect(connected, hello, span, viewCenter, waterfallRate, bandWidthPx) {
        delay(120)  // a pinch changes the span every frame: send once it settles
        // Bins follow the screen width (one per pixel, 1024 at most, to spare 4G data).
        if (connected && hello != null && hello.spectrumSource != "off" && (bandWidthPx > 0 || waterfallRate == 0)) {
            val bins = if (bandWidthPx > 0) bandWidthPx.coerceIn(128, 1024) else 768
            c.setSpectrum(viewCenter, span, bins, waterfallRate.toDouble())
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        newerApp?.let { tag ->
            Text(
                "Nouvelle version de l'appli disponible ($tag) : touchez ici pour la télécharger.",
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .clickable(enabled = !locked) {
                        runCatching {
                            context.startActivity(
                                android.content.Intent(
                                    android.content.Intent.ACTION_VIEW,
                                    android.net.Uri.parse(fr.yvespetit.androidnb.nb.BoardFiles.RELEASES_URL),
                                ),
                            )
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (tab == 0) {
                HomeTab(
                    c = c, dial = dial, step = step, rit = rit, span = span, viewCenter = viewCenter,
                    waterfallRate = waterfallRate, filterLow = filterLow, filterHigh = filterHigh,
                    permissionError = setupMessage ?: permissionError, installing = installing, muteTx = muteTx, onMuteTx = {
                        muteTx = it
                        prefs.edit().putBoolean("mute_rx_tx", it).apply()
                    },
                    onListen = { listen() }, onTune = { tuneTo(it) }, onStep = { step = it }, onRit = { setRit(it) },
                    onSpan = { span = it }, onBandWidth = { bandWidthPx = it },
                    locked = locked, onLock = { locked = it }, smeterS9 = smeterS9, spectrumShare = spectrumShare, spectrumRange = spectrumRange,
                )
            } else {
                SettingsTab(
                    txTab = tab == 2,
                    c = c, prefs = prefs, host = host, port = port,
                    onHost = { host = it }, onPort = { port = it }, onListen = { listen() },
                    permissionError = permissionError,
                    waterfallRate = waterfallRate, onWaterfallRate = { waterfallRate = it },
                    spectrumShare = spectrumShare, onSpectrumShare = {
                        spectrumShare = it
                        prefs.edit().putInt("spectrum_share", it).apply()
                    },
                    spectrumRange = spectrumRange, onSpectrumRange = {
                        spectrumRange = it
                        prefs.edit().putInt("spectrum_range_db", it).apply()
                    },
                    bufferPackets = bufferPackets, onBuffer = {
                        bufferPackets = it
                        c.setPrefillPackets(it)
                    },
                    tune = tune, onTune = {
                        tune = it
                        c.setTune(it)
                    },
                    arduino = arduino, onArduino = {
                        arduino = it
                        prefs.edit().putBoolean("arduino", it).apply()
                    },
                    calibrating = calibrating, calibMessage = calibMessage,
                    onCalibrate = { calibrating = true },
                    canCalibrate = connected && c.mqttUp && Qo100.isTransmitAllowed(Qo100.uplinkFor(dial)),
                    smeterS9 = smeterS9, onSmeterS9 = {
                        smeterS9 = it
                        prefs.edit().putFloat("smeter_s9_db", it.toFloat()).apply()
                    },
                )
            }
        }
        // Locked: no switching tab either.
        if (!locked) NavigationBar(windowInsets = WindowInsets(0)) {
            NavigationBarItem(selected = tab == 0, onClick = { tab = 0 }, icon = { Text("📡") }, label = { Text("Accueil") })
            NavigationBarItem(selected = tab == 1, onClick = { tab = 1 }, icon = { Text("🎧") }, label = { Text("Réglages\nréception", style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, lineHeight = 13.sp) })
            if (hello?.tx == true || tab == 2) {
                NavigationBarItem(selected = tab == 2, onClick = { tab = 2 }, icon = { Text("🎙") }, label = { Text("Réglages\némission", style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, lineHeight = 13.sp) })
            }
        }
    }
}

@Composable
private fun HomeTab(
    c: NbConnection, dial: Long, step: Long, rit: Int, span: Int, viewCenter: Long, waterfallRate: Int,
    filterLow: Int, filterHigh: Int, permissionError: String?, installing: Boolean, muteTx: Boolean, onMuteTx: (Boolean) -> Unit,
    onListen: () -> Unit, onTune: (Long) -> Unit, onStep: (Long) -> Unit, onRit: (Int) -> Unit,
    onSpan: (Int) -> Unit, onBandWidth: (Int) -> Unit,
    locked: Boolean, onLock: (Boolean) -> Unit, smeterS9: Double, spectrumShare: Int, spectrumRange: Int,
) {
    val status = c.status
    val hello = c.hello
    val homeContext = LocalContext.current
    val prefs = homeContext.getSharedPreferences("nb", android.content.Context.MODE_PRIVATE)
    val appVersion = remember {
        runCatching { homeContext.packageManager.getPackageInfo(homeContext.packageName, 0).versionName }
            .getOrNull()?.let { "v$it" }
    }
    val connected = c.link == NbConnection.Link.CONNECTED
    var goTo by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("QO-100 NB", style = MaterialTheme.typography.titleMedium)
            appVersion?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            LockGuard(locked) { HelpButton() }
            Spacer(modifier = Modifier.weight(1f))
            LockGuard(locked) {
                BeaconBadge(status) { hz ->
                    prefs.edit().putLong("beacon_hz", hz).apply()
                    c.setBeacon(hz)
                }
            }
            LinkBadge(c.link)
            LockButton(locked, onLock)
        }
        val problem = when {
            permissionError != null -> permissionError
            c.link != NbConnection.Link.DISCONNECTED && !c.mqttUp -> "MQTT de la carte injoignable (port 1883)"
            c.link != NbConnection.Link.DISCONNECTED && c.boardMode == "datv" -> "Réception DATV en cours : la bande étroite reprendra à son arrêt."
            else -> c.lastError
        }
        problem?.let {
            Text(it, color = if (installing) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall, maxLines = 3)
        }

        // Band: spectrum and waterfall; tap or drag to tune, pinch to zoom.
        if (hello != null && hello.spectrumSource != "off" && waterfallRate > 0) {
            LockGuard(locked, Modifier.weight(1f).fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    BandView(
                        waterfall = c.waterfall, version = c.waterfallVersion, dialHz = dial,
                        filterLowHz = filterLow, filterHighHz = filterHigh, ritHz = rit, onTune = onTune,
                        onZoom = { f -> onSpan(kotlin.math.round(span / f).toInt().coerceIn(MIN_SPAN_HZ, spans[0].first)) },
                        viewLeftHz = (if (viewCenter != 0L) viewCenter else hello.centerHz) - span / 2,
                        viewSpanHz = span,
                        spectrumShare = spectrumShare / 100f,
                        spectrumRangeDb = spectrumRange.toFloat(),
                        modifier = Modifier.weight(1f).heightIn(min = 120.dp).onSizeChanged { onBandWidth(it.width) },
                    )
                    ChipRow(if (spans.any { it.first == span }) "Vue" else "Vue ${formatSpan(span)}", spans, spans.firstOrNull { it.first == span }, { it.second }) { onSpan(it.first) }
                }
            }
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }

        // Frequency: − / + by the step, tap the figure to type one.
        LockGuard(locked, Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedButton(onClick = { onTune(dial - step) }) { Text("−") }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f).clickable { goTo = true },
                    ) {
                        Text(Qo100.formatMHz(dial), fontFamily = FontFamily.Monospace, fontSize = 28.sp, maxLines = 1)
                        val up = Qo100.uplinkFor(dial)
                        Text(
                            "TX " + Qo100.formatMHz(up) + if (Qo100.isTransmitAllowed(up)) "" else " (hors zone)",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    OutlinedButton(onClick = { onTune(dial + step) }) { Text("+") }
                }
                // Narrow title and gaps: the four steps fit on a small phone.
                ChipRow("Pas", steps, step, { if (it >= 1000) "${it / 1000} kHz" else "$it Hz" }, titleWidth = 34.dp, gap = 4.dp, onPick = onStep)

                // RIT: listen beside the dial, the uplink stays put.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        String.format(Locale.FRANCE, "RIT %+d", rit), modifier = Modifier.width(72.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (rit != 0) Color(0xFFFFD54F) else MaterialTheme.colorScheme.onSurface,
                    )
                    Slider(
                        value = rit.toFloat(), valueRange = ritRange,
                        onValueChange = { onRit((Math.round(it / 10f) * 10)) },
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { onRit(0) }, enabled = rit != 0) { Text("0") }
                }
            }
        }
        SMeter(status?.signalDb, smeterS9)

        // Mute in TX and three memories: tap recalls, long press stores the dial.
        LockGuard(locked, Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (hello?.tx == true) {
                    FilterChip(selected = muteTx, onClick = { onMuteTx(!muteTx) }, label = { Text("Muet TX") })
                }
                for (slot in 1..3) MemoryChip(slot, dial, onTune, modifier = Modifier.weight(1f))
            }
        }
        // Bottom row, under the thumb: START / STOP beside the PTT.
        val startStop: @Composable RowScope.() -> Unit = {
            LockGuard(locked, Modifier.weight(1f)) {
                StartStopButton(c, installing, onListen, Modifier.fillMaxWidth())
            }
        }
        if (hello?.tx == true) {
            TxControls(c, dial, connected, locked, startStop)
        } else {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { startStop() }
        }
    }
    if (goTo) GoToDialog(dial, onDismiss = { goTo = false }, onGo = {
        onTune(it)
        goTo = false
    })
}

/** "?" beside the title: opens the user manual in the browser. */
@Composable
private fun HelpButton() {
    val context = LocalContext.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(28.dp).clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .clickable {
                runCatching {
                    context.startActivity(
                        android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(MANUAL_URL)),
                    )
                }.onFailure {
                    android.widget.Toast.makeText(context, "Aucun navigateur pour ouvrir le mode d'emploi", android.widget.Toast.LENGTH_SHORT).show()
                }
            },
    ) {
        Text("?", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}

/**
 * While [locked], [content] ignores every touch: a transparent layer above
 * it takes them all (only the PTT and the lock button stay outside).
 */
@Composable
private fun LockGuard(locked: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier) {
        content()
        if (locked) {
            Box(
                Modifier.matchParentSize().pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                    }
                },
            )
        }
    }
}

/**
 * Screen lock. Unlocked, a tap locks; locked, only a long press unlocks (a
 * tap just says so), so a stray touch does not undo it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LockButton(locked: Boolean, onLock: (Boolean) -> Unit) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    fun toast(text: String) = android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_SHORT).show()
    fun change(lock: Boolean) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        onLock(lock)
        toast(if (lock) "Écran verrouillé : seul le PTT répond. Appui long sur le cadenas pour déverrouiller." else "Écran déverrouillé")
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(width = 34.dp, height = 28.dp).clip(RoundedCornerShape(8.dp))
            .background(if (locked) Color(0xFFFFB300) else Color(0xFF404040))
            .combinedClickable(
                onClickLabel = if (locked) "Déverrouiller l'écran (appui long)" else "Verrouiller l'écran",
                onClick = { if (locked) toast("Appui long sur le cadenas pour déverrouiller") else change(true) },
                onLongClick = { if (locked) change(false) },
            ),
    ) {
        Text(if (locked) "🔒" else "🔓", fontSize = 14.sp)
    }
}

private const val MANUAL_URL = "https://github.com/F4HSL-Yves/Android-NB/blob/main/docs/mode-emploi.md"

/** Memory slot: tap tunes to it, long press stores the current dial. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MemoryChip(slot: Int, dial: Long, onTune: (Long) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = context.getSharedPreferences("nb", android.content.Context.MODE_PRIVATE)
    var hz by remember { mutableLongStateOf(prefs.getLong("mem$slot", 0L)) }
    val label = if (hz == 0L) "M$slot" else
        String.format(Locale.FRANCE, "M%d %.1f", slot, (hz % 1_000_000L) / 1000.0)
    val active = hz != 0L && hz == dial
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.height(32.dp).clip(RoundedCornerShape(8.dp))
            .background(if (active) MaterialTheme.colorScheme.secondaryContainer else Color(0xFF2A2A2A))
            .combinedClickable(
                onClick = {
                    if (hz != 0L) onTune(hz)
                    else android.widget.Toast.makeText(context, "Appui long pour mémoriser en M$slot", android.widget.Toast.LENGTH_SHORT).show()
                },
                onLongClick = {
                    hz = dial
                    prefs.edit().putLong("mem$slot", dial).apply()
                    android.widget.Toast.makeText(context, "M$slot = ${Qo100.formatMHz(dial)}", android.widget.Toast.LENGTH_SHORT).show()
                },
            ),
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

@Composable
private fun GoToDialog(dial: Long, onDismiss: () -> Unit, onGo: (Long) -> Unit) {
    var text by remember {
        mutableStateOf(java.math.BigDecimal.valueOf(dial).movePointLeft(6).stripTrailingZeros().toPlainString().replace('.', ','))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Aller à") },
        text = {
            OutlinedTextField(
                value = text, onValueChange = { text = it }, label = { Text("Fréquence (MHz)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        },
        confirmButton = { TextButton(onClick = { Qo100.parseMHz(text)?.let(onGo) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

/** PTT and RF gain: the transmit controls used during a QSO. */
@Composable
private fun TxControls(c: NbConnection, dial: Long, connected: Boolean, locked: Boolean, startStop: @Composable RowScope.() -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("nb", android.content.Context.MODE_PRIVATE) }
    // The gain chosen here is saved and enforced on the board (at START and
    // at each PTT): SDR Console, for one, leaves its own (-40 dB). Until one
    // is chosen, the slider follows the board's.
    val saved = remember { if (prefs.contains("tx_gain_db")) prefs.getInt("tx_gain_db", -10) else null }
    var gain by remember { mutableFloatStateOf(saved?.toFloat() ?: -30f) }
    var gainTouched by remember { mutableStateOf(saved != null) }
    var micError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { saved?.let { c.wantedTxGainDb = it } }
    LaunchedEffect(c.txGainDb) { if (!gainTouched) c.txGainDb?.let { gain = it.toFloat() } }
    val allowed = Qo100.isTransmitAllowed(Qo100.uplinkFor(dial))
    val active = c.ptt != NbConnection.Ptt.OFF
    // Checked at each press, not at composition: a value computed then stays
    // stale after the user grants the microphone, and every press would only
    // ask Android again (which answers at once, so nothing seemed to happen).
    fun micGranted() = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        micError = if (granted) null else "Micro refusé : autorise le micro pour QO-100 NB dans les réglages."
    }
    val line = when {
        micError != null -> micError
        !allowed -> "Fréquence hors de la zone d'émission"
        c.pttMessage.isNotEmpty() -> c.pttMessage
        else -> null
    }
    line?.let {
        Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 2,
            color = if (c.ptt == NbConnection.Ptt.OFF) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
    }
    LockGuard(locked, Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(String.format(Locale.FRANCE, "Gain TX %.0f dB", gain), modifier = Modifier.width(104.dp),
                style = MaterialTheme.typography.bodySmall)
            Slider(
                value = gain, valueRange = -50f..0f, steps = 49,
                onValueChange = {
                    gain = Math.round(it).toFloat()
                    gainTouched = true
                },
                onValueChangeFinished = {
                    prefs.edit().putInt("tx_gain_db", gain.toInt()).apply()
                    c.setTxGain(gain.toInt())
                },
                enabled = c.mqttUp && c.callsign != null,
            )
        }
    }
    // PTT last: right above the tab bar, under the thumb, beside START / STOP.
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    startStop()
    Button(
        onClick = {
            when {
                active -> c.pttOff()
                !micGranted() -> micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                else -> c.pttOn()
            }
        },
        enabled = active || (connected && c.mqttUp && allowed),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (active) Color(0xFFC62828) else Color(0xFF2E7D32),
            contentColor = Color.White,
        ),
        modifier = Modifier.weight(2f).height(56.dp),
    ) {
        Text(
            when (c.ptt) {
                NbConnection.Ptt.OFF -> "PTT"
                NbConnection.Ptt.STARTING -> "PTT…"
                NbConnection.Ptt.ON -> if (c.tx?.tune == true) "PORTEUSE" else "ÉMISSION"
                NbConnection.Ptt.STOPPING -> "Arrêt…"
            },
            fontSize = 18.sp, maxLines = 1,
        )
    }
    }
}

/**
 * START / STOP: START asks the board for nb mode and connects; while nbd
 * starts it reads "Ça démarre…" (a tap cancels); once connected, STOP
 * disconnects and gives the board's radio back (SDR Console can use it).
 */
@Composable
private fun StartStopButton(c: NbConnection, installing: Boolean, onStart: () -> Unit, modifier: Modifier = Modifier) {
    val stop = { c.disconnect(releaseBoard = true) }
    if (installing) {
        OutlinedButton(onClick = {}, enabled = false, modifier = modifier.height(56.dp)) {
            Text("Installation…", maxLines = 1, softWrap = false, fontSize = 14.sp)
        }
        return
    }
    when (c.link) {
        NbConnection.Link.DISCONNECTED -> Button(
            onClick = onStart, modifier = modifier.height(56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1565C0), contentColor = Color.White),
        ) { Text("START", fontSize = 18.sp, maxLines = 1) }
        NbConnection.Link.CONNECTING -> OutlinedButton(onClick = stop, modifier = modifier.height(56.dp)) {
            Text("Ça démarre…", maxLines = 1, softWrap = false, fontSize = 14.sp)
        }
        NbConnection.Link.CONNECTED -> OutlinedButton(onClick = stop, modifier = modifier.height(56.dp)) {
            Text("STOP", fontSize = 18.sp, maxLines = 1)
        }
    }
}

@Composable
private fun SettingsTab(
    txTab: Boolean,
    c: NbConnection, prefs: android.content.SharedPreferences,
    host: String, port: String, onHost: (String) -> Unit, onPort: (String) -> Unit, onListen: () -> Unit,
    permissionError: String?,
    waterfallRate: Int, onWaterfallRate: (Int) -> Unit, bufferPackets: Int, onBuffer: (Int) -> Unit,
    spectrumShare: Int, onSpectrumShare: (Int) -> Unit, spectrumRange: Int, onSpectrumRange: (Int) -> Unit,
    tune: Boolean, onTune: (Boolean) -> Unit,
    arduino: Boolean, onArduino: (Boolean) -> Unit,
    calibrating: Boolean, calibMessage: String?, onCalibrate: () -> Unit, canCalibrate: Boolean,
    smeterS9: Double, onSmeterS9: (Double) -> Unit,
) {
    val status = c.status
    val hello = c.hello
    val connected = c.link == NbConnection.Link.CONNECTED
    val context = LocalContext.current
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      if (!txTab) {
        Section("Connexion")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = host, onValueChange = { onHost(it.trim()) }, label = { Text("Carte") },
                singleLine = true, modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = port, onValueChange = { onPort(it.filter(Char::isDigit)) }, label = { Text("Port") },
                singleLine = true, modifier = Modifier.width(96.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        }
        Text(
            "START / STOP est sur l'accueil. STOP rend la radio de la carte : SDR Console peut alors s'en servir.",
            style = MaterialTheme.typography.bodySmall,
        )
        permissionError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        BoardInstallSection(host)
      }

        if (txTab && hello?.tx != true) Text("Cette carte n'émet pas (nbd lancé sans --tx).", style = MaterialTheme.typography.bodySmall)
        if (txTab && hello?.tx == true) {
            Section("Émission")
            var micGain by rememberSaveable { mutableStateOf(prefs.getInt("mic_gain_db", 0).toFloat()) }
            var eqBass by rememberSaveable { mutableStateOf(prefs.getInt("eq_bass", 0).toFloat()) }
            var eqTreble by rememberSaveable { mutableStateOf(prefs.getInt("eq_treble", 0).toFloat()) }
            var comp by rememberSaveable { mutableStateOf(prefs.getBoolean("comp", false)) }
            DbSlider("Micro", micGain, -10f..30f, connected) {
                micGain = it
                prefs.edit().putInt("mic_gain_db", it.toInt()).apply()
                c.setMicGain(it.toInt())
            }
            DbSlider("Graves", eqBass, -12f..12f, connected) {
                eqBass = it
                prefs.edit().putInt("eq_bass", it.toInt()).apply()
                c.setTxEq(it.toInt(), eqTreble.toInt())
            }
            DbSlider("Aigus", eqTreble, -12f..12f, connected) {
                eqTreble = it
                prefs.edit().putInt("eq_treble", it.toInt()).apply()
                c.setTxEq(eqBass.toInt(), it.toInt())
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = comp, onClick = {
                    comp = !comp
                    prefs.edit().putBoolean("comp", comp).apply()
                    c.setCompressor(comp)
                }, label = { Text("Compresseur") })
                FilterChip(selected = tune, onClick = { onTune(!tune) }, label = { Text("Porteuse 1 kHz") })
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("PTT par l'Arduino", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(checked = arduino, enabled = c.ptt == NbConnection.Ptt.OFF, onCheckedChange = onArduino)
            }

            Section("Correction TX")
            var calText by rememberSaveable { mutableStateOf(prefs.getInt("tx_cal", 0).toString()) }
            LaunchedEffect(c.txCal) { c.txCal?.let { calText = it.hz.toString() } }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = calText, onValueChange = { calText = it.filter { ch -> ch.isDigit() || ch == '-' } },
                    label = { Text("Correction (Hz)") }, singleLine = true, modifier = Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Button(onClick = {
                    calText.toIntOrNull()?.coerceIn(-50000, 50000)?.let {
                        prefs.edit().putInt("tx_cal", it).apply()
                        c.setTxCal(it)
                    }
                }) { Text("OK") }
            }
            // The microphone is asked for on the press itself (same reason as the PTT).
            val calMicLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                if (granted) onCalibrate()
            }
            Button(
                onClick = {
                    if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        onCalibrate()
                    } else {
                        calMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                enabled = !calibrating && canCalibrate,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (calibrating) "Calibration en cours…" else "Calibrer (émet la porteuse quelques secondes)") }
            calibMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            c.txCal?.let {
                Text(
                    String.format(Locale.FRANCE, "Dernière mesure : porteuse reçue à %+.0f Hz, correction %+d Hz", it.measuredHz, it.hz),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            val tx = c.tx
            val board = buildList {
                c.callsign?.let { add(it) }
                c.txMuted?.let { add(if (it) "RF coupée" else "RF active") }
                c.arduinoPtt?.let { add("Arduino PTT " + if (it) "on" else "off") }
                c.paTempC?.let { add(String.format(Locale.FRANCE, "PA %.1f °C", it)) }
                c.lnbPolar?.let { add("LNB " + if (it.toIntOrNull() != null) "$it V" else it) }
            }
            if (board.isNotEmpty()) Text(board.joinToString(" • "), style = MaterialTheme.typography.bodySmall)
            if (tx != null && tx.state == "on") {
                Text(
                    String.format(
                        Locale.FRANCE, "Niveau micro %.0f dB • ALC %.1f dB • sortie %.1f dB • %.0f s",
                        tx.micDb, tx.alcDb, tx.outDb, tx.onS,
                    ) + if (tx.underruns > 0) " • trous ${tx.underruns}" else "",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

      if (!txTab) {
        Section("Réception")
        ChipRow("Filtre", filters, filters.firstOrNull { it.low == status?.filterLowHz && it.high == status?.filterHighHz }, { it.label }) {
            prefs.edit().putInt("filter_low_hz", it.low).putInt("filter_high_hz", it.high).apply()
            c.setFilter(it.low, it.high)
        }
        run {
            var rxAuto by remember { mutableStateOf(prefs.getInt("rx_gain_db", -1) < 0) }
            var rxGain by remember { mutableStateOf(prefs.getInt("rx_gain_db", -1).let { if (it < 0) 40 else it }.toFloat()) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Gain RX", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(64.dp))
                FilterChip(
                    selected = rxAuto, enabled = connected,
                    onClick = {
                        rxAuto = !rxAuto
                        val db = if (rxAuto) null else Math.round(rxGain)
                        prefs.edit().putInt("rx_gain_db", db ?: -1).apply()
                        c.setRxGain(db)
                    },
                    label = { Text("Auto") },
                )
                Text(
                    if (rxAuto) "AGC de la carte" else String.format(Locale.FRANCE, "%.0f dB", rxGain),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (!rxAuto) {
                DbSlider("Gain RX", rxGain, 0f..70f, connected) {
                    rxGain = it
                    prefs.edit().putInt("rx_gain_db", Math.round(it)).apply()
                    c.setRxGain(Math.round(it))
                }
            }
        }
        ChipRow("AGC", agcModes, agcModes.firstOrNull { it.second == status?.agc }, { it.first }) {
            prefs.edit().putInt("agc", it.second).apply()
            c.setAgc(it.second)
        }
        ChipRow("Bruit", nrModes, nrModes.firstOrNull { it.second == status?.nr }, { it.first }) {
            prefs.edit().putInt("nr", it.second).apply()
            c.setNr(it.second)
        }
        ChipRow("Chute", waterfallRates, waterfallRate, { if (it == 0) "Off" else "$it/s" }, onPick = onWaterfallRate)
        ChipRow("Spectre", spectrumShares, spectrumShare, { "$it %" }, onPick = onSpectrumShare)
        ChipRow("Échelle", spectrumRanges, spectrumRange, { "$it dB" }, onPick = onSpectrumRange)
        ChipRow("Débit", bitrates, status?.bitrate, { "${it / 1000}k" }) {
            prefs.edit().putInt("bitrate", it).apply()
            c.setBitrate(it)
        }
        ChipRow("Tampon", buffers, bufferPackets, { "${it * 20} ms" }, onPick = onBuffer)
        Text("S-mètre", style = MaterialTheme.typography.bodyMedium)
        DbSlider("S9 à", smeterS9.toFloat(), -100f..20f, true) { onSmeterS9(it.toDouble()) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = false, enabled = status != null,
                onClick = { status?.let { onSmeterS9(SMeterScale.s9ForNoiseAtS2(it.signalDb)) } },
                label = { Text("Bruit = S2") },
            )
            Text(
                "Sur une fréquence sans signal : le bruit s'affiche alors S2 (6 dB par point S).",
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f),
            )
        }

        Section("État")
        BeaconPanel(status)
        val s = c.stats
        Text(
            String.format(
                Locale.FRANCE, "Audio %.1f kbit/s • tampon %d ms • perdus %d • jetés %d • coupures %d",
                s.kbps, s.bufferMs, s.lost, s.discarded, s.underruns,
            ) + if (s.waterfallKbps > 0) String.format(Locale.FRANCE, " • chute %.0f kbit/s", s.waterfallKbps) else "",
            style = MaterialTheme.typography.bodySmall,
        )
        hello?.let {
            Text(
                "nbd ${it.source} • chute ${it.spectrumSource} • ${Qo100.formatMHz(it.minFreqHz)} – ${Qo100.formatMHz(it.maxFreqHz)}" +
                    (status?.let { st -> " • ${st.clients} client(s)" } ?: ""),
                style = MaterialTheme.typography.bodySmall,
            )
        }
      }
    }
}

/** Installs or updates nbd and its scripts on the board, from the APK, over ssh. */
@Composable
private fun BoardInstallSection(host: String) {
    val context = LocalContext.current
    val installer = remember { fr.yvespetit.androidnb.nb.BoardInstaller(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf(installer.password()) }
    var running by remember { mutableStateOf(false) }
    val lines = remember { mutableStateListOf<String>() }
    // Android 17: ssh to the board needs "Local network" too.
    val netLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) lines.add("Android refuse l'accès au réseau local : autorise « Réseau local » pour QO-100 NB.")
    }
    fun netGranted() = Build.VERSION.SDK_INT < 37 ||
        context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED
    Section("Installer sur la carte")
    Text(
        "START installe ou met à jour QO-100 NB sur la carte tout seul, avec le mot de passe root " +
            "par défaut de Tezuka (analog). Si tu l'as changé, saisis-le ici et installe une fois. " +
            "Le firmware Tezuka n'est pas modifié.",
        style = MaterialTheme.typography.bodySmall,
    )
    if (!installer.available()) {
        Text("Cette version de l'appli ne contient pas nbd (version de développement).",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        return
    }
    OutlinedTextField(
        value = password, onValueChange = { password = it }, label = { Text("Mot de passe root de la carte") },
        singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Button(
            enabled = !running && host.isNotBlank() && password.isNotEmpty(),
            onClick = {
                if (!netGranted()) {
                    netLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
                } else {
                    running = true
                    lines.clear()
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            runCatching {
                                installer.install(host, password) { line -> scope.launch { lines.add(line) } }
                            }
                        }
                        result.exceptionOrNull()?.let { lines.add("Échec : ${it.message}") }
                        running = false
                    }
                }
            },
        ) { Text(if (running) "Installation…" else "Installer / mettre à jour") }
        TextButton(enabled = !running, onClick = {
            installer.forgetHost(host)
            lines.clear()
            lines.add("Clé ssh de $host oubliée : elle sera mémorisée à la prochaine installation.")
        }) { Text("Oublier la clé") }
    }
    lines.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
}

@Composable
private fun Section(title: String) {
    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 6.dp))
}

/** Slider in whole dB; onDone runs when the finger lifts. */
@Composable
private fun DbSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, enabled: Boolean, onDone: (Float) -> Unit) {
    var v by remember(value) { mutableFloatStateOf(value) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(String.format(Locale.FRANCE, "%s %+.0f dB", label, v), modifier = Modifier.width(112.dp),
            style = MaterialTheme.typography.bodySmall)
        Slider(
            value = v, valueRange = range, steps = (range.endInclusive - range.start).toInt() - 1,
            onValueChange = { v = Math.round(it).toFloat() },
            onValueChangeFinished = { onDone(v) },
            enabled = enabled,
        )
    }
}

/** The three QO-100 NB beacons the receiver can lock on: name, frequency. */
private val beacons = listOf(
    "basse" to Qo100.CW_BEACON_HZ,
    "PSK" to Qo100.PSK_BEACON_HZ,
    "haute" to Qo100.UPPER_BEACON_HZ,
)

/** Lock state of the beacon; a tap picks which beacon to lock on. */
@Composable
private fun BeaconBadge(st: NbProtocol.Status?, onPick: (Long) -> Unit) {
    val status = st ?: return
    val (mark, color) = when (status.beacon) {
        NbProtocol.BeaconState.LOCKED -> "✓" to Color(0xFF2E7D32)
        NbProtocol.BeaconState.HOLDOVER -> "~" to Color(0xFFF9A825)
        NbProtocol.BeaconState.SEARCHING -> "?" to Color(0xFFC62828)
        else -> return
    }
    val name = beacons.firstOrNull { kotlin.math.abs(it.second - status.beaconHz) < 1000 }?.first ?: "balise"
    var open by remember { mutableStateOf(false) }
    Box {
        Text(
            "$name $mark ▾", color = Color.White, style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(color).clickable { open = true }
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Text("Balise de synchro", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
            beacons.forEach { (label, hz) ->
                DropdownMenuItem(
                    text = { Text((if (kotlin.math.abs(hz - status.beaconHz) < 1000) "● " else "○ ") + "$label  ${Qo100.formatMHz(hz)}") },
                    onClick = {
                        open = false
                        onPick(hz)
                    },
                )
            }
        }
    }
}

@Composable
private fun LinkBadge(link: NbConnection.Link) {
    val (text, color) = when (link) {
        NbConnection.Link.CONNECTED -> "connecté" to Color(0xFF2E7D32)
        NbConnection.Link.CONNECTING -> "connexion…" to Color(0xFFF9A825)
        NbConnection.Link.DISCONNECTED -> "arrêté" to Color(0xFF616161)
    }
    Text(
        text, color = Color.White, style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(color).padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
private fun BeaconPanel(status: NbProtocol.Status?) {
    val (label, color) = when (status?.beacon) {
        NbProtocol.BeaconState.LOCKED -> "Balise verrouillée" to Color(0xFF2E7D32)
        NbProtocol.BeaconState.HOLDOVER -> "Balise perdue, correction maintenue" to Color(0xFFF9A825)
        NbProtocol.BeaconState.SEARCHING -> "Recherche de la balise" to Color(0xFFC62828)
        else -> "Balise : pas d'information" to Color(0xFF616161)
    }
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = 0.25f)).padding(12.dp),
    ) {
        Text(label, style = MaterialTheme.typography.titleSmall)
        if (status != null) {
            Text(
                String.format(
                    Locale.FRANCE, "Correction LNB %+.1f Hz • dérive %+.2f Hz/s • SNR %.0f dB",
                    status.correctionHz, status.driftHzPerS, status.snrDb,
                ),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

private val meterGreen = Color(0xFF4CAF50)
private val meterRed = Color(0xFFE53935)

/** S-meter: S1…S9 then +10…+60 dB, green up to S9 and red above (see SMeterScale). */
@Composable
private fun SMeter(db: Double?, s9: Double) {
    val target = db?.let { SMeterScale.fraction(it, s9) }?.toFloat() ?: 0f
    val f by animateFloatAsState(target, tween(120, easing = LinearEasing), label = "smeter")
    val s9f = SMeterScale.S9_FRACTION.toFloat()
    val over = db != null && db >= s9
    Column {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                db?.let { SMeterScale.label(it, s9) } ?: "S —",
                fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.bodyMedium,
                color = if (over) meterRed else MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                db?.let { String.format(Locale.FRANCE, "%.1f dB", it) } ?: "",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().height(24.dp)) {
            val w = maxWidth
            Box(Modifier.width(w).height(8.dp).background(Color(0xFF303030)))
            Box(Modifier.offset(x = w * s9f).width(w * (1 - s9f)).height(8.dp).background(meterRed.copy(alpha = 0.18f)))
            Box(Modifier.width(w * kotlin.math.min(f, s9f)).height(8.dp).background(meterGreen.copy(alpha = 0.95f)))
            Box(Modifier.offset(x = w * s9f).width(w * kotlin.math.max(f - s9f, 0f)).height(8.dp).background(meterRed))
            SMeterScale.ticks.forEach { (pos, label) ->
                val x = pos.toFloat()
                Box(Modifier.offset(x = w * x - 0.5.dp, y = 8.dp).width(1.dp).height(4.dp).background(Color(0xFF8C8C8C)))
                Text(
                    label, fontSize = 9.sp, fontFamily = FontFamily.Monospace, maxLines = 1, softWrap = false,
                    textAlign = TextAlign.Center,
                    color = if (x > s9f + 0.01f) meterRed else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.offset(x = minOf(w * x - 15.dp, w - 22.dp), y = 11.dp).width(30.dp),
                )
            }
        }
    }
}

@Composable
private fun <T> ChipRow(
    title: String, items: List<T>, selected: T?, label: (T) -> String,
    titleWidth: Dp = 64.dp, gap: Dp = 6.dp, onPick: (T) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(gap),
        modifier = Modifier.horizontalScroll(rememberScrollState()),
    ) {
        Text(title, modifier = Modifier.width(titleWidth), style = MaterialTheme.typography.bodyMedium)
        items.forEach { item ->
            FilterChip(selected = item == selected, onClick = { onPick(item) }, label = { Text(label(item)) })
        }
    }
}
