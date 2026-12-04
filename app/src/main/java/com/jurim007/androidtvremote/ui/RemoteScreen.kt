package com.jurim007.androidtvremote.ui

import android.Manifest
import android.content.pm.PackageManager
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.Input
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt
import com.jurim007.androidtvremote.data.RemoteLayoutPreferences
import com.jurim007.androidtvremote.data.protocol.TvRemoteProtocol
import com.jurim007.androidtvremote.domain.RemoteCommand
import com.jurim007.androidtvremote.domain.RemoteOption
import com.jurim007.androidtvremote.domain.TvAppShortcut
import com.jurim007.androidtvremote.domain.TvConnectionPhase
import com.jurim007.androidtvremote.domain.TvConnectionState
import com.jurim007.androidtvremote.domain.TvDevice
import com.jurim007.androidtvremote.domain.TvCapability
import com.jurim007.androidtvremote.domain.TvPlatform
import com.jurim007.androidtvremote.domain.tvTypeLabel
import com.jurim007.androidtvremote.ui.theme.RemoteAccent
import com.jurim007.androidtvremote.ui.theme.RemoteBorder
import com.jurim007.androidtvremote.ui.theme.RemoteMuted
import com.jurim007.androidtvremote.ui.theme.RemoteSurface
import com.jurim007.androidtvremote.ui.theme.RemoteSurfaceHighlight
import com.jurim007.androidtvremote.ui.theme.RemoteText
import kotlin.math.abs

private val SurfaceShape = RoundedCornerShape(34.dp)

@Composable
internal fun RemoteScreen(
    layout: RemoteLayoutPreferences,
    viewModel: RemoteViewModel,
    modifier: Modifier = Modifier,
) {
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var connectionDialogMode by rememberSaveable { mutableStateOf<String?>(null) }
    val shortcuts = layout.shortcuts.items
    val shortcutTvId = layout.shortcuts.tvId
    val options = layout.options
    val touchpadEnabled = layout.touchpadEnabled
    val savedTvs = layout.savedTvs
    val discoveredDevices by viewModel.discoveredDevices.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val selectedTv = savedTvs.firstOrNull { it.id == shortcutTvId } ?: connectionState.device
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message, duration = noticeDuration(message))
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val selectedPlatform = selectedTv?.platform ?: TvPlatform.ANDROID_TV
    // Controls the selected TV can't do are hidden, such as the microphone on webOS.
    val capabilities = selectedTv?.capabilities ?: TvCapability.entries.toSet()
    val showMicrophone = RemoteOption.MICROPHONE in options && TvCapability.MICROPHONE in capabilities
    val canUseMicrophone = connectionState.phase == TvConnectionPhase.CONNECTED &&
        connectionState.supportedFeatures and TvRemoteProtocol.VOICE_FEATURES == TvRemoteProtocol.VOICE_FEATURES
    val microphonePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) {
            viewModel.microphonePermissionDenied()
        } else if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            viewModel.startVoice()
        }
    }
    LaunchedEffect(showMicrophone, settingsOpen, connectionDialogMode) {
        if (!showMicrophone || settingsOpen || connectionDialogMode != null) viewModel.cancelVoice()
    }
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) viewModel.onAppForeground()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(lifecycleOwner, viewModel, connectionDialogMode) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    viewModel.cancelVoice()
                    viewModel.stopHolding()
                    viewModel.stopDiscovery()
                    viewModel.cancelPairing()
                    viewModel.onAppBackground()
                }

                Lifecycle.Event.ON_START -> {
                    if (connectionDialogMode == "add") viewModel.startDiscovery()
                }

                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.stopHolding()
        }
    }

    // The support banner shows until closed. Its space is animated so the remote resizes smoothly.
    var supportBannerVisible by rememberSaveable { mutableStateOf(true) }
    var supportSheetOpen by rememberSaveable { mutableStateOf(false) }
    val supportBannerProgress by animateFloatAsState(
        targetValue = if (supportBannerVisible) 1f else 0f,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "support banner space",
    )
    val scope = rememberCoroutineScope()

    BoxWithConstraints(
        modifier = modifier
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF08080F),
                        Color(0xFF05050A),
                        Color(0xFF080811),
                    ),
                ),
            )
            // The system bars are hidden and only ever float over the remote, so they never resize
            // it. The top cutout is handled by the fit below, so the top and bottom gaps can match.
            .windowInsetsPadding(
                WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
            )
            .padding(horizontal = 20.dp),
    ) {
        val showShortcuts = RemoteOption.SHORTCUTS in options && shortcuts.isNotEmpty()
        val shortcutRows = if (showShortcuts) (shortcuts.size + ShortcutColumns - 1) / ShortcutColumns else 0
        val showSelector = RemoteOption.NAVIGATION_SELECTOR in options
        val bannerSpace = (SupportBannerHeight + SupportBannerGap) * supportBannerProgress
        val density = LocalDensity.current
        val cutoutTop = WindowInsets.displayCutout.getTop(density) / density.density
        val fit = fitRemote(
            height = maxHeight.value,
            width = maxWidth.value,
            shortcutRows = shortcutRows,
            showSelector = showSelector,
            reservedBottom = bannerSpace,
            minTopGap = if (cutoutTop > 0f) cutoutTop + 10f else 10f,
        )
        val selectorWidth = (maxWidth * 0.7f).coerceIn(220.dp, 282.dp).coerceAtMost(maxWidth)
        val sideWidth = (maxWidth * 0.18f).coerceIn(56.dp, 72.dp)

        CompositionLocalProvider(LocalRemoteVibration provides (RemoteOption.VIBRATION in options)) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(fit.topGap.dp))
                DeviceHeader(
                    selectedTv = selectedTv,
                    savedTvs = savedTvs,
                    connectionState = connectionState,
                    onSelectTv = viewModel::connect,
                    onRepairTv = { connectionDialogMode = "repair" },
                    onAddTv = { connectionDialogMode = "add" },
                    onCommand = viewModel::send,
                    onOpenSettings = { settingsOpen = true },
                    typeBadge = tvTypeLabel(selectedTv, connectionState)
                        .takeIf { RemoteOption.TV_TYPE_BADGE in options },
                    showPower = TvCapability.POWER in capabilities,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(fit.headerHeight.dp),
                )
                if (showShortcuts) {
                    Spacer(Modifier.height(fit.shortcutsGap.dp))
                    AppShortcutsGrid(
                        shortcuts = shortcuts,
                        tvId = shortcutTvId,
                        tileHeight = fit.shortcutTileHeight.dp,
                        onLaunchApp = { shortcut ->
                            if (connectionState.device == null || connectionState.device?.id == shortcutTvId) {
                                viewModel.send(RemoteCommand.LaunchApp(shortcut.packageName))
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (showSelector) {
                    Spacer(Modifier.height(fit.selectorGap.dp))
                    NavigationModeSelector(
                        touchpadEnabled = touchpadEnabled,
                        onModeChange = viewModel::setTouchpadEnabled,
                        modifier = Modifier.width(selectorWidth).height(fit.selectorHeight.dp),
                    )
                }
                Spacer(Modifier.height(fit.padGap.dp))
                RemoteControls(
                    viewModel = viewModel,
                    touchpadEnabled = touchpadEnabled,
                    showVolume = RemoteOption.VOLUME in options && TvCapability.VOLUME in capabilities,
                    showChannel = RemoteOption.CHANNEL in options && TvCapability.CHANNELS in capabilities,
                    showMicrophone = showMicrophone,
                    canUseMicrophone = canUseMicrophone,
                    voiceState = voiceState,
                    onMicrophoneClick = {
                        when {
                            voiceState != VoiceState.IDLE -> viewModel.stopVoice()
                            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                                PackageManager.PERMISSION_GRANTED -> viewModel.startVoice()
                            else -> microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    sideWidth = sideWidth,
                    dpadHeight = fit.padHeight.dp,
                    buttonRowGap = fit.buttonRowGap.dp,
                    bottomButtonSize = fit.bottomButtonSize.dp,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(fit.utilityGap.dp))
                UtilityBar(
                    showMute = RemoteOption.MUTE in options && TvCapability.MUTE in capabilities,
                    showSource = RemoteOption.SOURCE in options && TvCapability.SOURCE in capabilities,
                    onCommand = viewModel::send,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(fit.utilityHeight.dp),
                )
            }
        }
        if (supportBannerProgress > 0f) {
            SupportBanner(
                onOpen = { supportSheetOpen = true },
                onDismiss = { supportBannerVisible = false },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = fit.bottomGap.dp)
                    .graphicsLayer {
                        alpha = supportBannerProgress
                        translationY = (1f - supportBannerProgress) *
                            (SupportBannerHeight + fit.bottomGap).dp.toPx()
                    },
            )
        }
        RemoteNoticeHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = fit.bottomGap.dp + bannerSpace.dp),
        )
    }
    if (supportSheetOpen) {
        // Purchases go through Google Play once the app is published there.
        fun notYet(message: String) {
            supportSheetOpen = false
            scope.launch { snackbarHostState.showSnackbar(message, duration = noticeDuration(message)) }
        }
        SupportSheet(
            price = SupportPricePlaceholder,
            onPurchase = { notYet("Not available yet\nPurchases open once TVControl is on Google Play.") },
            onRestore = { notYet("Nothing to restore\nThere’s no purchase to restore yet.") },
            onDismiss = { supportSheetOpen = false },
        )
    }
    if (settingsOpen) {
        val settingsState = rememberSaveableStateHolder()
        if (connectionDialogMode == null) {
            settingsState.SaveableStateProvider(shortcutTvId.orEmpty()) {
                val tclInputsTvIds by viewModel.tclInputsTvIds.collectAsStateWithLifecycle()
                RemoteSettingsDialog(
                    shortcuts = shortcuts,
                    options = options,
                    onOptionChange = viewModel::setRemoteOption,
                    tclInputsEnabled = connectionState.device?.id in tclInputsTvIds,
                    onTclInputsChange = viewModel::setTclInputsEnabled,
                    onRestoreDefaults = { viewModel.restoreRemoteDefaults(shortcutTvId) },
                    onManageTvs = { connectionDialogMode = "manage" },
                    onShortcutsChange = { viewModel.saveShortcuts(shortcutTvId, it) },
                    connectionState = connectionState,
                    platform = selectedPlatform,
                    capabilities = capabilities,
                    defaultShortcuts = viewModel.defaultShortcuts(selectedTv, connectionState),
                    installedApps = connectionState.installedApps
                        ?.takeIf { connectionState.device?.id == selectedTv?.id },
                    // Billing comes with Google Play; until then nobody is a supporter.
                    isSupporter = false,
                    onOpenSupport = {
                        settingsOpen = false
                        supportSheetOpen = true
                    },
                    onDismiss = { settingsOpen = false },
                )
            }
        }
    }
    connectionDialogMode?.let { mode ->
        TvConnectionDialog(
            savedTvs = savedTvs,
            discoveredDevices = discoveredDevices,
            connectionState = connectionState,
            manageOnly = mode == "manage",
            repairDevice = selectedTv.takeIf { mode == "repair" },
            onStartDiscovery = viewModel::startDiscovery,
            onStopDiscovery = viewModel::stopDiscovery,
            onBeginPairing = viewModel::beginPairing,
            onCompletePairing = viewModel::completePairing,
            onConnect = viewModel::connect,
            onRename = viewModel::renameTv,
            onRemove = viewModel::removeTv,
            onCancelPairing = viewModel::cancelPairing,
            onDismiss = { connectionDialogMode = null },
        )
    }
}

@Composable
private fun DeviceHeader(
    selectedTv: TvDevice?,
    savedTvs: List<TvDevice>,
    connectionState: TvConnectionState,
    onSelectTv: (TvDevice) -> Unit,
    onRepairTv: () -> Unit,
    onAddTv: () -> Unit,
    onCommand: (RemoteCommand) -> Unit,
    onOpenSettings: () -> Unit,
    typeBadge: String?,
    showPower: Boolean,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val isSelectedConnected =
        selectedTv != null &&
            connectionState.device?.id == selectedTv.id &&
            connectionState.phase == TvConnectionPhase.CONNECTED
    val connectionColor = when {
        isSelectedConnected -> Color(0xFF52D18A)
        selectedTv != null &&
            connectionState.device?.id == selectedTv.id &&
            connectionState.phase in setOf(TvConnectionPhase.CONNECTING, TvConnectionPhase.PAIRING) ->
            Color(0xFFFFC857)
        selectedTv != null &&
            connectionState.device?.id == selectedTv.id &&
            connectionState.phase == TvConnectionPhase.ERROR ->
            Color(0xFFFF7373)
        else -> Color(0xFF777887)
    }

    Row(
        modifier = modifier
            .clip(SurfaceShape)
            .background(surfaceBrush())
            .border(1.dp, RemoteBorder.copy(alpha = 0.48f), SurfaceShape)
            .padding(start = 18.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Filled.Tv,
            contentDescription = null,
            tint = RemoteText,
            modifier = Modifier.size(34.dp),
        )
        Spacer(Modifier.width(18.dp))
        // The name gives way to the badge and power button and shortens with an ellipsis.
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f, fill = false)) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .combinedClickable(
                            onClick = { menuExpanded = true },
                            onLongClick = { menuExpanded = true },
                        )
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = selectedTv?.name ?: "Select a TV",
                        modifier = Modifier.weight(1f, fill = false),
                        color = RemoteText,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(9.dp))
                    Box(
                        Modifier
                            .size(9.dp)
                            .background(connectionColor, CircleShape),
                    )
                    Spacer(Modifier.width(12.dp))
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = "Choose TV",
                        tint = RemoteAccent,
                        modifier = Modifier.size(22.dp),
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    modifier = Modifier
                        .widthIn(min = 220.dp),
                    shape = RoundedCornerShape(24.dp),
                    containerColor = Color(0xE611121E),
                    tonalElevation = 0.dp,
                    shadowElevation = 18.dp,
                    border = BorderStroke(1.dp, RemoteBorder.copy(alpha = 0.74f)),
                ) {
                    KeepPopupFullScreen()
                    if (savedTvs.isEmpty()) {
                        DropdownMenuItem(
                            text = { Text("No saved TVs") },
                            onClick = {},
                            enabled = false,
                        )
                    } else {
                        savedTvs.forEach { device ->
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            Modifier
                                                .size(8.dp)
                                                .background(
                                                    if (
                                                        isSelectedConnected &&
                                                        connectionState.device.id == device.id
                                                    ) {
                                                        Color(0xFF52D18A)
                                                    } else {
                                                        Color(0xFF777887)
                                                    },
                                                    CircleShape,
                                                ),
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text(device.name)
                                    }
                                },
                                onClick = {
                                    menuExpanded = false
                                    onSelectTv(device)
                                },
                            )
                        }
                    }
                    if (connectionState.needsPairing && connectionState.device?.id == selectedTv?.id) {
                        DropdownMenuItem(
                            text = { Text("Pair again") },
                            onClick = {
                                menuExpanded = false
                                onRepairTv()
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Icon(Icons.Filled.Add, contentDescription = "Add TV") },
                        onClick = {
                            menuExpanded = false
                            onAddTv()
                        },
                    )
                    HorizontalDivider(color = RemoteBorder.copy(alpha = 0.55f))
                    DropdownMenuItem(
                        text = { Text("Remote settings") },
                        onClick = {
                            menuExpanded = false
                            onOpenSettings()
                        },
                    )
                }
            }
            if (typeBadge != null) {
                Spacer(Modifier.width(10.dp))
                TvTypeBadge(typeBadge)
            }
        }
        if (showPower) {
            Spacer(Modifier.width(8.dp))
            RemoteTapTarget(
                description = "Power",
                onClick = { onCommand(RemoteCommand.Power) },
                modifier = Modifier.size(54.dp),
                shape = CircleShape,
                background = Brush.linearGradient(
                    listOf(
                        RemoteSurfaceHighlight.copy(alpha = 0.62f),
                        RemoteSurface.copy(alpha = 0.96f),
                    ),
                ),
                border = RemoteBorder.copy(alpha = 0.32f),
            ) {
                Icon(
                    imageVector = Icons.Filled.PowerSettingsNew,
                    contentDescription = null,
                    tint = Color(0xFFFF3448),
                    modifier = Modifier.size(34.dp),
                )
            }
        }
    }
}

@Composable
private fun TvTypeBadge(label: String) {
    Text(
        text = label,
        color = RemoteAccent,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.3.sp,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .clip(CircleShape)
            .background(RemoteAccent.copy(alpha = 0.10f))
            .border(1.dp, RemoteAccent.copy(alpha = 0.32f), CircleShape)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    )
}

@Composable
private fun AppShortcutsGrid(
    shortcuts: List<TvAppShortcut>,
    tvId: String?,
    tileHeight: androidx.compose.ui.unit.Dp,
    onLaunchApp: (TvAppShortcut) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(vertical = ShortcutGridPadding.dp),
        verticalArrangement = Arrangement.spacedBy(ShortcutRowGap.dp),
    ) {
        shortcuts.chunked(ShortcutColumns).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { shortcut ->
                    key(tvId, shortcut.packageName) {
                        RemoteTapTarget(
                            description = shortcut.name,
                            onClick = { onLaunchApp(shortcut) },
                            modifier = Modifier.weight(1f).height(tileHeight),
                            shape = CircleShape,
                            background = surfaceBrush(),
                            border = RemoteBorder.copy(alpha = 0.78f),
                        ) {
                            ShortcutIcon(
                                shortcut = shortcut,
                                modifier = if (shortcut.iconUri == null &&
                                    shortcutIconAsset(shortcut.packageName, shortcut.name) == "primevideo.svg"
                                ) {
                                    Modifier.size(width = 56.dp, height = 28.dp)
                                } else {
                                    Modifier.size(width = 42.dp, height = 25.dp)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

private const val NavigationAnimationMillis = 210
private const val ShortcutColumns = 4

@Composable
private fun NavigationModeSelector(
    touchpadEnabled: Boolean,
    onModeChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val position by animateFloatAsState(
        targetValue = if (touchpadEnabled) 1f else 0f,
        animationSpec = tween(NavigationAnimationMillis),
        label = "navigation selector position",
    )
    BoxWithConstraints(
        modifier
            .clip(CircleShape)
            .background(surfaceBrush())
            .border(1.dp, RemoteBorder, CircleShape)
            .selectableGroup(),
    ) {
        val halfWidth = maxWidth / 2
        val highlightInset = 3.dp
        Box(
            Modifier
                .offset { IntOffset((halfWidth.toPx() * position).roundToInt(), 0) }
                .fillMaxHeight()
                .width(halfWidth)
                .padding(highlightInset)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF454377), Color(0xFF302F57)),
                    ),
                    CircleShape,
                )
                .border(
                    1.dp,
                    RemoteAccent.copy(alpha = 0.65f),
                    CircleShape,
                ),
        )
        Row(Modifier.fillMaxSize()) {
            listOf(false, true).forEach { isTouchpad ->
                val selected = touchpadEnabled == isTouchpad
                val emphasis by animateColorAsState(
                    targetValue = if (selected) RemoteText else RemoteMuted,
                    animationSpec = tween(NavigationAnimationMillis),
                    label = "navigation option emphasis",
                )
                Row(
                    modifier = Modifier.weight(1f).fillMaxHeight().clip(CircleShape).selectable(
                        selected = selected,
                        role = Role.RadioButton,
                        onClick = { if (!selected) onModeChange(isTouchpad) },
                    ),
                    horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        if (isTouchpad) Icons.Filled.TouchApp else Icons.Filled.Gamepad,
                        contentDescription = null,
                        tint = emphasis,
                        modifier = Modifier.size(21.dp),
                    )
                    Text(
                        if (isTouchpad) "Touchpad" else "D-pad",
                        color = emphasis,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun RemoteControls(
    viewModel: RemoteViewModel,
    touchpadEnabled: Boolean,
    showVolume: Boolean,
    showChannel: Boolean,
    showMicrophone: Boolean,
    canUseMicrophone: Boolean,
    voiceState: VoiceState,
    onMicrophoneClick: () -> Unit,
    sideWidth: androidx.compose.ui.unit.Dp,
    dpadHeight: androidx.compose.ui.unit.Dp,
    buttonRowGap: androidx.compose.ui.unit.Dp,
    bottomButtonSize: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(dpadHeight),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showVolume) {
                SideControl(
                    width = sideWidth,
                    repeatCommands = listOf(RemoteCommand.VolumeUp, RemoteCommand.VolumeDown),
                    viewModel = viewModel,
                    centerIcon = Icons.AutoMirrored.Filled.VolumeUp,
                    topIcon = Icons.Filled.Add,
                    bottomIcon = Icons.Filled.Remove,
                    groupDescription = "Volume",
                    modifier = Modifier.fillMaxHeight(),
                )
            }
            val padEntrance = remember { Animatable(1f) }
            var lastMode by remember { mutableStateOf(touchpadEnabled) }
            LaunchedEffect(touchpadEnabled) {
                if (lastMode != touchpadEnabled) {
                    lastMode = touchpadEnabled
                    padEntrance.snapTo(0f)
                    padEntrance.animateTo(1f, tween(NavigationAnimationMillis))
                }
            }
            Box(
                Modifier.weight(1f).fillMaxHeight().graphicsLayer {
                    alpha = 0.3f + padEntrance.value * 0.7f
                    scaleX = 0.98f + padEntrance.value * 0.02f
                    scaleY = scaleX
                },
            ) {
                if (touchpadEnabled) {
                    Touchpad(viewModel, Modifier.fillMaxSize())
                } else {
                    DPad(viewModel, Modifier.fillMaxSize())
                }
            }
            if (showChannel) {
                SideControl(
                    width = sideWidth,
                    repeatCommands = listOf(RemoteCommand.ChannelUp, RemoteCommand.ChannelDown),
                    viewModel = viewModel,
                    centerLabel = "CH",
                    topIcon = Icons.Filled.KeyboardArrowUp,
                    bottomIcon = Icons.Filled.KeyboardArrowDown,
                    groupDescription = "Channel",
                    modifier = Modifier.fillMaxHeight(),
                )
            }
        }
        Spacer(Modifier.height(buttonRowGap))
        Box(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RemoteTapTarget(
                    description = "Back",
                    onClick = { viewModel.send(RemoteCommand.Back) },
                    modifier = Modifier.size(bottomButtonSize),
                    shape = CircleShape,
                    background = surfaceBrush(),
                    border = RemoteBorder.copy(alpha = 0.7f),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        tint = RemoteText,
                        modifier = Modifier.size(34.dp),
                    )
                }
                if (showMicrophone) {
                    val active = canUseMicrophone && voiceState != VoiceState.IDLE
                    RemoteTapTarget(
                        description = when {
                            !canUseMicrophone -> "Voice search unavailable"
                            voiceState == VoiceState.STARTING -> "Cancel voice search"
                            voiceState == VoiceState.LISTENING -> "Stop listening"
                            voiceState == VoiceState.FINISHING -> "Finishing voice search"
                            else -> "Start voice search"
                        },
                        onClick = onMicrophoneClick,
                        enabled = canUseMicrophone,
                        modifier = Modifier.size(bottomButtonSize),
                        shape = CircleShape,
                        background = surfaceBrush(),
                        border = if (active) RemoteAccent else RemoteBorder.copy(alpha = 0.7f),
                    ) {
                        Icon(
                            imageVector = if (active) Icons.Filled.Stop else Icons.Filled.Mic,
                            contentDescription = null,
                            tint = when {
                                active -> RemoteAccent
                                canUseMicrophone -> RemoteText
                                else -> RemoteMuted
                            },
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }
                RemoteTapTarget(
                    description = "Home",
                    onClick = { viewModel.send(RemoteCommand.Home) },
                    modifier = Modifier.size(bottomButtonSize),
                    shape = CircleShape,
                    background = surfaceBrush(),
                    border = RemoteBorder.copy(alpha = 0.7f),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Home,
                        contentDescription = null,
                        tint = RemoteText,
                        modifier = Modifier.size(34.dp),
                    )
                }
            }
            // The status floats just below the buttons so it never changes the layout's height.
            if (voiceState != VoiceState.IDLE) {
                Text(
                    text = when (voiceState) {
                        VoiceState.LISTENING -> "Listening…"
                        VoiceState.FINISHING -> "Finishing voice search…"
                        else -> "Starting voice search…"
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .offset(y = 18.dp),
                    color = RemoteAccent,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun SideControl(
    width: androidx.compose.ui.unit.Dp,
    repeatCommands: List<RemoteCommand>,
    viewModel: RemoteViewModel,
    modifier: Modifier = Modifier,
    centerIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    centerLabel: String? = null,
    topIcon: androidx.compose.ui.graphics.vector.ImageVector,
    bottomIcon: androidx.compose.ui.graphics.vector.ImageVector,
    groupDescription: String,
) {
    Column(
        modifier = modifier
            .width(width)
            .clip(RoundedCornerShape(42.dp))
            .background(surfaceBrush())
            .border(1.dp, RemoteBorder.copy(alpha = 0.78f), RoundedCornerShape(42.dp))
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        listOf(topIcon, centerIcon, bottomIcon).forEachIndexed { index, icon ->
            if (icon == null) {
                Text(
                    text = centerLabel.orEmpty(),
                    color = RemoteText,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.semantics {
                        contentDescription = "$groupDescription indicator"
                    },
                )
            } else if (index == 1 && centerIcon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = "$groupDescription indicator",
                    tint = RemoteText,
                    modifier = Modifier.size(34.dp),
                )
            } else {
                val command = if (index == 0) repeatCommands[0] else repeatCommands[1]
                HoldTarget(
                    description = if (index == 0) {
                        "$groupDescription up"
                    } else {
                        "$groupDescription down"
                    },
                    onStart = { viewModel.startHolding(command) },
                    onStop = viewModel::stopHolding,
                    onAccessibleClick = { viewModel.send(command) },
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .fillMaxHeight()
                        .heightIn(max = 68.dp),
                ) { pressed ->
                    ControlGlyph(
                        icon = icon,
                        modifier = Modifier.size(34.dp),
                        pressed = pressed,
                    )
                }
            }
        }
    }
}

@Composable
private fun DPad(
    viewModel: RemoteViewModel,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(36.dp))
            .background(surfaceBrush())
            .border(1.5.dp, RemoteBorder.copy(alpha = 0.9f), RoundedCornerShape(36.dp)),
    ) {
        val centerSize = minOf(maxWidth * 0.55f, maxHeight * 0.5f).coerceAtMost(116.dp)
        val verticalArrowHeight = (maxHeight * 0.3f).coerceAtMost(62.dp)
        val arrowWidth = (maxWidth * 0.34f).coerceAtLeast(52.dp)
        val sideArrowOffset = (maxWidth - centerSize) / 4 - arrowWidth / 2
        HoldTarget(
            description = "Navigate up",
            onStart = { viewModel.startHolding(RemoteCommand.Up) },
            onStop = viewModel::stopHolding,
            onAccessibleClick = { viewModel.send(RemoteCommand.Up) },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 12.dp)
                .width(arrowWidth)
                .height(verticalArrowHeight),
        ) { pressed ->
            ControlGlyph(
                icon = Icons.Filled.KeyboardArrowUp,
                modifier = Modifier.size(40.dp),
                pressed = pressed,
            )
        }
        HoldTarget(
            description = "Navigate left",
            onStart = { viewModel.startHolding(RemoteCommand.Left) },
            onStop = viewModel::stopHolding,
            onAccessibleClick = { viewModel.send(RemoteCommand.Left) },
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(arrowWidth)
                .height(76.dp),
        ) { pressed ->
            ControlGlyph(
                icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                modifier = Modifier.offset(x = sideArrowOffset).size(40.dp),
                pressed = pressed,
            )
        }
        HoldTarget(
            description = "Navigate right",
            onStart = { viewModel.startHolding(RemoteCommand.Right) },
            onStop = viewModel::stopHolding,
            onAccessibleClick = { viewModel.send(RemoteCommand.Right) },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(arrowWidth)
                .height(76.dp),
        ) { pressed ->
            ControlGlyph(
                icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                modifier = Modifier.offset(x = -sideArrowOffset).size(40.dp),
                pressed = pressed,
            )
        }
        HoldTarget(
            description = "Navigate down",
            onStart = { viewModel.startHolding(RemoteCommand.Down) },
            onStop = viewModel::stopHolding,
            onAccessibleClick = { viewModel.send(RemoteCommand.Down) },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp)
                .width(arrowWidth)
                .height(verticalArrowHeight),
        ) { pressed ->
            ControlGlyph(
                icon = Icons.Filled.KeyboardArrowDown,
                modifier = Modifier.size(40.dp),
                pressed = pressed,
            )
        }
        RemoteTapTarget(
            description = "OK",
            onClick = { viewModel.send(RemoteCommand.Select) },
            modifier = Modifier
                .size(centerSize)
                .align(Alignment.Center),
            shape = CircleShape,
            background = surfaceBrush(),
            border = RemoteBorder.copy(alpha = 0.78f),
        ) {
            Text(
                text = "OK",
                color = RemoteText,
                fontSize = 23.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun Touchpad(
    viewModel: RemoteViewModel,
    modifier: Modifier = Modifier,
) {
    val feedback = remoteClickFeedback()
    val currentFeedback by rememberUpdatedState(feedback)
    val thresholdPx = with(androidx.compose.ui.platform.LocalDensity.current) { 48.dp.toPx() }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(36.dp))
            .background(surfaceBrush())
            .border(1.5.dp, RemoteBorder.copy(alpha = 0.9f), RoundedCornerShape(36.dp))
            .pointerInput(viewModel, thresholdPx) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    var holding = false
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.isConsumed) break
                            change.consume()

                            if (!holding) {
                                val delta = change.position - down.position
                                val horizontal = abs(delta.x) >= abs(delta.y)
                                val distance = if (horizontal) abs(delta.x) else abs(delta.y)
                                if (distance >= thresholdPx) {
                                    val command = if (horizontal) {
                                        if (delta.x > 0) RemoteCommand.Right else RemoteCommand.Left
                                    } else {
                                        if (delta.y > 0) RemoteCommand.Down else RemoteCommand.Up
                                    }
                                    currentFeedback()
                                    viewModel.startHolding(command)
                                    holding = true
                                }
                            }

                            if (!change.pressed) {
                                if (!holding && change.position.isInside(size)) {
                                    currentFeedback()
                                    viewModel.send(RemoteCommand.Select)
                                }
                                break
                            }
                        }
                    } finally {
                        if (holding) viewModel.stopHolding()
                    }
                }
            }
            .semantics {
                role = Role.Button
                contentDescription = "Touchpad. Swipe and hold to repeat, tap to select."
                onClick(label = "Select") {
                    feedback()
                    viewModel.send(RemoteCommand.Select)
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Filled.TouchApp,
                contentDescription = null,
                tint = RemoteText,
                modifier = Modifier.size(38.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Swipe and hold to repeat",
                color = RemoteText,
                fontSize = 15.sp,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Tap to select",
                color = RemoteMuted,
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun UtilityBar(
    showMute: Boolean,
    showSource: Boolean,
    onCommand: (RemoteCommand) -> Unit,
    modifier: Modifier = Modifier,
) {
    var typeDialogOpen by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .clip(SurfaceShape)
            .background(surfaceBrush())
            .border(1.dp, RemoteBorder.copy(alpha = 0.7f), SurfaceShape)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showMute) {
            UtilityAction(
                description = "Mute",
                onClick = { onCommand(RemoteCommand.Mute) },
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.VolumeOff,
                    contentDescription = null,
                    tint = RemoteText,
                    modifier = Modifier.size(30.dp),
                )
            }
            UtilityDivider()
        }
        if (showSource) {
            UtilityAction(
                description = "Source",
                onClick = { onCommand(RemoteCommand.Source) },
                modifier = Modifier.weight(1.2f),
                label = "Source",
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Input,
                    contentDescription = null,
                    tint = RemoteText,
                    modifier = Modifier.size(28.dp),
                )
            }
            UtilityDivider()
        }
        UtilityAction(
            description = "Type text",
            onClick = { typeDialogOpen = true },
            modifier = Modifier.weight(1f),
            label = "Type",
        ) {
            Icon(
                imageVector = Icons.Filled.Keyboard,
                contentDescription = null,
                tint = RemoteText,
                modifier = Modifier.size(28.dp),
            )
        }
    }

    if (typeDialogOpen) {
        TypeTextDialog(
            onSend = { text -> onCommand(RemoteCommand.SendText(text)) },
            onEnter = { text ->
                onCommand(RemoteCommand.Enter(text))
                typeDialogOpen = false
            },
            onDelete = { onCommand(RemoteCommand.Delete) },
            onDismiss = { typeDialogOpen = false },
        )
    }
}

@Composable
private fun UtilityAction(
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    icon: @Composable () -> Unit,
) {
    RemoteTapTarget(
        description = description,
        onClick = onClick,
        modifier = modifier.fillMaxHeight(),
        shape = RoundedCornerShape(22.dp),
        background = Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)),
        border = Color.Transparent,
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            icon()
            if (label != null) {
                Spacer(Modifier.width(10.dp))
                Text(
                    text = label,
                    color = RemoteText,
                    fontSize = 14.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun UtilityDivider() {
    Box(
        Modifier
            .width(1.dp)
            .fillMaxHeight(0.72f)
            .background(RemoteBorder.copy(alpha = 0.88f)),
    )
}

@Composable
private fun TypeTextDialog(
    onSend: (String) -> Unit,
    onEnter: (String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val feedback = remoteClickFeedback()
    var value by rememberSaveable { mutableStateOf("") }
    fun sendDraft() {
        if (value.isNotBlank()) {
            onSend(value)
            value = ""
        }
    }
    val dialogShape = RoundedCornerShape(28.dp)
    AlertDialog(
        modifier = Modifier.border(
            1.dp,
            RemoteBorder.copy(alpha = 0.88f),
            dialogShape,
        ),
        onDismissRequest = onDismiss,
        shape = dialogShape,
        containerColor = Color(0xF011121E),
        tonalElevation = 0.dp,
        title = {
            KeepDialogFullScreen()
            Text("Type to TV")
        },
        text = {
            ResizeDialogForKeyboard()
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Text") },
                    trailingIcon = {
                        IconButton(onClick = {
                            feedback()
                            onDelete()
                        }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Backspace,
                                contentDescription = "Delete character on TV",
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Send,
                    ),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (value.isNotBlank()) {
                                feedback()
                                sendDraft()
                            }
                        },
                    ),
                )
                OutlinedButton(
                    onClick = {
                        feedback()
                        sendDraft()
                    },
                    enabled = value.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Send text")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                feedback()
                onEnter(value)
            }) {
                Text("Enter")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}

@Composable
private fun MessageDialog(message: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = {
            KeepDialogFullScreen()
            Text(message)
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("OK")
            }
        },
    )
}

@Composable
private fun HoldTarget(
    description: String,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onAccessibleClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (pressed: Boolean) -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }
    val feedback = remoteClickFeedback()
    val currentFeedback by rememberUpdatedState(feedback)
    val currentOnStart by rememberUpdatedState(onStart)
    val currentOnStop by rememberUpdatedState(onStop)
    Box(
        modifier = modifier
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var started = false
                    try {
                        pressed = true
                        started = true
                        currentFeedback()
                        currentOnStart()
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed || !change.position.isInside(size)) break
                            change.consume()
                        }
                    } finally {
                        pressed = false
                        if (started) currentOnStop()
                    }
                }
            }
            .semantics {
                role = Role.Button
                contentDescription = description
                onClick(label = description) {
                    feedback()
                    onAccessibleClick()
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        content(pressed)
    }
}

@Composable
private fun ControlGlyph(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    pressed: Boolean,
) {
    val glowAlpha by animateFloatAsState(
        targetValue = if (pressed) 0.14f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "remoteControlGlow",
    )
    val tint by animateColorAsState(
        targetValue = if (pressed) Color.White else RemoteText,
        label = "remoteControlTint",
    )
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(RemoteAccent.copy(alpha = glowAlpha)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = modifier,
        )
    }
}

@Composable
private fun RemoteTapTarget(
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(24.dp),
    background: Brush,
    border: Color,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val feedback = remoteClickFeedback()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val glowAlpha by animateFloatAsState(
        targetValue = if (pressed) 0.12f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "remoteTapGlow",
    )
    Box(
        modifier = modifier
            .clip(shape)
            .background(background)
            .background(RemoteAccent.copy(alpha = glowAlpha), shape)
            .border(1.dp, border, shape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClickLabel = description,
                onClick = {
                    feedback()
                    onClick()
                },
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

private val LocalRemoteVibration = staticCompositionLocalOf { true }

@Composable
private fun remoteClickFeedback(): () -> Unit {
    val enabled = LocalRemoteVibration.current
    val view = LocalView.current
    return {
        if (enabled) view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
    }
}

private fun surfaceBrush(): Brush = Brush.linearGradient(
    colors = listOf(
        RemoteSurfaceHighlight.copy(alpha = 0.92f),
        RemoteSurface.copy(alpha = 0.98f),
        Color(0xFF0D0E19),
    ),
)

private fun Offset.isInside(size: IntSize): Boolean =
    x >= 0f && y >= 0f && x < size.width && y < size.height

