package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.model.AnimationCategory
import com.example.model.AnimationSpec
import com.example.model.MediaKind
import com.example.model.StickerDraft
import com.example.model.StickerFont
import com.example.model.StickerItem
import com.example.model.StickerTextLayer
import com.example.model.TextAnimationEngine
import com.example.model.TextAnimationType
import com.example.ui.components.BusyOverlay
import com.example.ui.components.mohTextFieldColors
import com.example.ui.theme.MohBlack
import com.example.ui.theme.MohBorderGray
import com.example.ui.theme.MohCardSurface
import com.example.ui.theme.MohCrimson
import com.example.ui.theme.MohElevatedSurface
import com.example.ui.theme.MohSoftGray
import com.example.ui.theme.MohWhite
import com.example.ui.viewmodel.StickerStudioViewModel
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val STICKER_COLOR_SWATCHES = listOf(
    0xFFFFFFFF,
    0xFF0A0A0C,
    0xFFB8202F,
    0xFFFFD54F,
    0xFF25D366,
    0xFF00E5FF,
    0xFFFF4081,
    0xFFFF6D00,
    0xFFAA00FF,
)

@Composable
fun StickerStudioScreen(
    packId: String,
    stickerId: String,
    onBack: () -> Unit,
    onSavedToPack: () -> Unit,
    onOpenChatPreview: (StickerItem) -> Unit,
    studioViewModel: StickerStudioViewModel = viewModel(),
) {
    LaunchedEffect(packId, stickerId) {
        studioViewModel.loadSticker(packId, stickerId)
    }

    val sticker by studioViewModel.sticker.collectAsStateWithLifecycle()
    val draft by studioViewModel.draft.collectAsStateWithLifecycle()
    val frames by studioViewModel.previewFrames.collectAsStateWithLifecycle()
    val frameDurations by studioViewModel.frameDurations.collectAsStateWithLifecycle()
    val selectedTextId by studioViewModel.selectedTextId.collectAsStateWithLifecycle()
    val canUndo by studioViewModel.canUndo.collectAsStateWithLifecycle()
    val canRedo by studioViewModel.canRedo.collectAsStateWithLifecycle()
    val isSaving by studioViewModel.isSaving.collectAsStateWithLifecycle()

    var activeTab by remember { mutableIntStateOf(0) } // 0=Text, 1=Animations, 2=Duration (video only)
    var activeAnimCategory by remember { mutableStateOf(AnimationCategory.ENTRANCE) }

    val fontFamilies = remember {
        StickerFont.entries.associate { it.id to FontFamily(Font(it.fontRes)) }
    }

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val errorText = stringResource(R.string.import_error)
    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = MohBlack,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            Surface(
                color = MohBlack,
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("studio_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                            tint = MohWhite,
                        )
                    }

                    // Undo & Redo icons at top of editor, grayed out when unavailable
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { studioViewModel.undo() },
                            enabled = canUndo,
                            modifier = Modifier
                                .alpha(if (canUndo) 1f else 0.32f)
                                .testTag("undo_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Undo,
                                contentDescription = stringResource(R.string.undo),
                                tint = MohWhite,
                            )
                        }
                        IconButton(
                            onClick = { studioViewModel.redo() },
                            enabled = canRedo,
                            modifier = Modifier
                                .alpha(if (canRedo) 1f else 0.32f)
                                .testTag("redo_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Redo,
                                contentDescription = stringResource(R.string.redo),
                                tint = MohWhite,
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IconButton(
                            onClick = {
                                studioViewModel.saveAndExportSticker(
                                    onError = {
                                        coroutineScope.launch {
                                            snackbarHostState.showSnackbar(errorText)
                                        }
                                    },
                                    onSaved = { saved -> onOpenChatPreview(saved) },
                                )
                            },
                            enabled = !isSaving,
                            modifier = Modifier.testTag("studio_preview_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Chat,
                                contentDescription = stringResource(R.string.preview_in_chat),
                                tint = MohWhite,
                            )
                        }
                        Button(
                            onClick = {
                                studioViewModel.saveAndExportSticker(
                                    onError = {
                                        coroutineScope.launch {
                                            snackbarHostState.showSnackbar(errorText)
                                        }
                                    },
                                    onSaved = { onSavedToPack() },
                                )
                            },
                            enabled = !isSaving,
                            colors = ButtonDefaults.buttonColors(containerColor = MohCrimson),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.heightIn(min = 40.dp).testTag("studio_save_button"),
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.save), maxLines = 1, fontSize = 13.sp)
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
            ) {
                // Interactive Gesture Canvas (512x512 square)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    GestureStickerCanvas(
                        frames = frames,
                        frameDurations = frameDurations,
                        draft = draft,
                        selectedTextId = selectedTextId,
                        fontFamilies = fontFamilies,
                        onSelectText = { studioViewModel.selectTextLayer(it) },
                        onBeginGesture = { studioViewModel.beginGesture() },
                        onMediaGesture = { dx, dy, zoom, rot ->
                            studioViewModel.applyMediaGesture(dx, dy, zoom, rot)
                        },
                        onTextGesture = { id, dx, dy, zoom, rot ->
                            studioViewModel.applyTextGesture(id, dx, dy, zoom, rot)
                        },
                        onEndGesture = { studioViewModel.endGesture() },
                    )
                }

                Text(
                    text = stringResource(R.string.gestures_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MohSoftGray,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                )

                // Control Panel Surface
                Surface(
                    color = MohCardSurface,
                    shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
                    border = BorderStroke(1.dp, MohBorderGray),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        TabRow(
                            selectedTabIndex = activeTab,
                            containerColor = MohCardSurface,
                            contentColor = MohWhite,
                            indicator = { tabPositions ->
                                TabRowDefaults.SecondaryIndicator(
                                    modifier = Modifier.tabIndicatorOffset(tabPositions[activeTab]),
                                    color = MohCrimson,
                                )
                            },
                        ) {
                            Tab(
                                selected = activeTab == 0,
                                onClick = { activeTab = 0 },
                                icon = { Icon(Icons.Filled.TextFields, null, modifier = Modifier.size(18.dp)) },
                                text = { Text(stringResource(R.string.tab_text), maxLines = 1) },
                                modifier = Modifier.testTag("tab_text"),
                            )
                            Tab(
                                selected = activeTab == 1,
                                onClick = { activeTab = 1 },
                                icon = { Icon(Icons.Filled.Animation, null, modifier = Modifier.size(18.dp)) },
                                text = { Text(stringResource(R.string.tab_animations), maxLines = 1) },
                                modifier = Modifier.testTag("tab_animations"),
                            )
                            if (sticker?.mediaKind == MediaKind.VIDEO) {
                                Tab(
                                    selected = activeTab == 2,
                                    onClick = { activeTab = 2 },
                                    icon = { Icon(Icons.Filled.Timer, null, modifier = Modifier.size(18.dp)) },
                                    text = { Text(stringResource(R.string.tab_duration), maxLines = 1) },
                                    modifier = Modifier.testTag("tab_duration"),
                                )
                            }
                        }

                        val selectedLayer = draft.textLayers.firstOrNull { it.id == selectedTextId }

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                        ) {
                            when (activeTab) {
                                0 -> TextToolsPanel(
                                    textLayers = draft.textLayers,
                                    selectedLayer = selectedLayer,
                                    fontFamilies = fontFamilies,
                                    onAddText = { studioViewModel.addTextLayer() },
                                    onSelectLayer = { studioViewModel.selectTextLayer(it) },
                                    onDeleteSelected = { studioViewModel.deleteSelectedText() },
                                    onUpdateSelected = { studioViewModel.updateSelectedText(it) },
                                )
                                1 -> AnimationsToolsPanel(
                                    selectedLayer = selectedLayer,
                                    activeCategory = activeAnimCategory,
                                    onSelectCategory = { activeAnimCategory = it },
                                    onAddText = { studioViewModel.addTextLayer() },
                                    onUpdateEntrance = { studioViewModel.updateEntranceAnimation(it) },
                                    onUpdateLoop = { studioViewModel.updateLoopAnimation(it) },
                                    onUpdateExit = { studioViewModel.updateExitAnimation(it) },
                                )
                                2 -> DurationToolsPanel(
                                    draft = draft,
                                    onChangeTrim = { studioViewModel.updateTrimDuration(it) },
                                    onChangeRange = { s, d -> studioViewModel.updateTrimRange(s, d) },
                                    onFinished = { studioViewModel.reloadPreviewFrames() },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (isSaving) {
        BusyOverlay(text = stringResource(R.string.rendering_sticker))
    }
    }
}

@Composable
private fun CheckerboardBackground() {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val cell = 18.dp.toPx()
        val cols = (size.width / cell).toInt() + 1
        val rows = (size.height / cell).toInt() + 1
        for (r in 0..rows) {
            for (c in 0..cols) {
                val dark = (r + c) % 2 == 0
                drawRect(
                    color = if (dark) Color(0xFF16161B) else Color(0xFF1F1F26),
                    topLeft = Offset(c * cell, r * cell),
                    size = Size(cell, cell),
                )
            }
        }
    }
}

@Composable
private fun GestureStickerCanvas(
    frames: List<Bitmap>,
    frameDurations: List<Int>,
    draft: StickerDraft,
    selectedTextId: String?,
    fontFamilies: Map<String, FontFamily>,
    onSelectText: (String?) -> Unit,
    onBeginGesture: () -> Unit,
    onMediaGesture: (Float, Float, Float, Float) -> Unit,
    onTextGesture: (String, Float, Float, Float, Float) -> Unit,
    onEndGesture: () -> Unit,
) {
    var canvasSize by remember { mutableStateOf(IntSize(512, 512)) }
    val density = LocalDensity.current
    val needsClock = frames.size > 1 || draft.hasAnimatedText()
    var elapsedSec by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(needsClock) {
        if (!needsClock) {
            elapsedSec = 0f
            return@LaunchedEffect
        }
        val startNs = System.nanoTime()
        while (true) {
            elapsedSec = (System.nanoTime() - startNs) / 1_000_000_000f
            delay(50L)
        }
    }

    val currentFrameBitmap = remember(frames, frameDurations, elapsedSec) {
        if (frames.isEmpty()) null
        else if (frames.size == 1) frames.first()
        else {
            val totalMs = frameDurations.sum().coerceAtLeast(100)
            val targetMs = ((elapsedSec * 1000f).toInt()) % totalMs
            var acc = 0
            var picked = frames.first()
            for (i in frames.indices) {
                acc += frameDurations.getOrElse(i) { 80 }
                if (targetMs <= acc) {
                    picked = frames[i]
                    break
                }
            }
            picked
        }
    }

    val currentSelectedTextId by rememberUpdatedState(selectedTextId)
    val currentCanvasSize by rememberUpdatedState(canvasSize)
    val currentOnBeginGesture by rememberUpdatedState(onBeginGesture)
    val currentOnMediaGesture by rememberUpdatedState(onMediaGesture)
    val currentOnTextGesture by rememberUpdatedState(onTextGesture)
    val currentOnEndGesture by rememberUpdatedState(onEndGesture)

    Box(
        modifier = Modifier
            .fillMaxWidth(0.74f)
            .aspectRatio(1f)
            .clip(RoundedCornerShape(24.dp))
            .border(1.5.dp, MohBorderGray, RoundedCornerShape(24.dp))
            .clipToBounds()
            .onSizeChanged { canvasSize = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    currentOnBeginGesture()
                    try {
                        do {
                            val event = awaitPointerEvent()
                            val pan = event.calculatePan()
                            val zoom = event.calculateZoom()
                            val rotation = event.calculateRotation()
                            val moved = pan != Offset.Zero || zoom != 1f || rotation != 0f
                            val sizeNow = currentCanvasSize
                            if (moved && sizeNow.width > 0 && sizeNow.height > 0) {
                                val dx = pan.x / sizeNow.width.toFloat()
                                val dy = pan.y / sizeNow.height.toFloat()
                                val targetTextId = currentSelectedTextId
                                if (targetTextId != null) {
                                    currentOnTextGesture(targetTextId, dx, dy, zoom, rotation)
                                } else {
                                    currentOnMediaGesture(dx, dy, zoom, rotation)
                                }
                                event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                    } finally {
                        currentOnEndGesture()
                    }
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                onSelectText(null)
            }
            .testTag("sticker_gesture_canvas"),
        contentAlignment = Alignment.Center,
    ) {
        CheckerboardBackground()

        // Media Layer
        if (currentFrameBitmap != null) {
            val m = draft.mediaTransform
            val frameImageBitmap = remember(currentFrameBitmap) { currentFrameBitmap.asImageBitmap() }
            Image(
                bitmap = frameImageBitmap,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = m.offsetX * canvasSize.width
                        translationY = m.offsetY * canvasSize.height
                        scaleX = m.scale
                        scaleY = m.scale
                        rotationZ = m.rotationDeg
                    },
            )
        }

        // Text Layers with live 28-animation preview (including sequential per-letter Ocean Wave)
        val totalCycleSec = 3.2f
        val canvasScaleRatio = with(density) { (canvasSize.width / 512f).coerceAtLeast(0.4f) }

        draft.textLayers.forEach { layer ->
            val eval = TextAnimationEngine.evaluate(layer, elapsedSec, totalCycleSec)
            if (eval.alpha > 0.01f && eval.visibleText.isNotEmpty()) {
                val isSelected = layer.id == selectedTextId
                val fontFamily = fontFamilies[layer.fontId] ?: FontFamily.Default
                val baseColor = eval.overrideColor ?: Color(layer.colorArgb)
                val finalColor = if (eval.shimmerProgress != null) {
                    val shimmerPulse = 0.65f + 0.35f * sin(eval.shimmerProgress * PI.toFloat())
                    Color(
                        red = (baseColor.red + (1f - baseColor.red) * shimmerPulse * 0.7f).coerceIn(0f, 1f),
                        green = (baseColor.green + (1f - baseColor.green) * shimmerPulse * 0.7f).coerceIn(0f, 1f),
                        blue = (baseColor.blue + (1f - baseColor.blue) * shimmerPulse * 0.7f).coerceIn(0f, 1f),
                    )
                } else baseColor

                val blurScaleBoost = if (eval.blurRadiusPx > 0.5f) {
                    1f + (eval.blurRadiusPx / 18f) * 0.14f
                } else 1f

                Box(
                    modifier = Modifier
                        .wrapContentSize(align = Alignment.Center, unbounded = true)
                        .graphicsLayer {
                            translationX = (layer.offsetX + eval.offsetXFraction) * canvasSize.width
                            translationY = (layer.offsetY + eval.offsetYFraction) * canvasSize.height
                            scaleX = layer.scale * eval.scaleX * blurScaleBoost
                            scaleY = layer.scale * eval.scaleY * blurScaleBoost
                            rotationZ = layer.rotationDeg + eval.rotationDeg
                            alpha = eval.alpha
                        }
                        .then(
                            if (isSelected) {
                                Modifier
                                    .border(1.5.dp, MohCrimson, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            } else {
                                Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            }
                        )
                        .clickable { onSelectText(layer.id) },
                    contentAlignment = Alignment.Center,
                ) {
                    val fontSize = (layer.fontSizeSp * canvasScaleRatio * 0.9f).sp

                    if (eval.letterWavePhase != null) {
                        // Sequential ocean wave: each letter rises and dips one after another
                        val wavePhase = eval.letterWavePhase
                        val lines = eval.visibleText.split("\n")
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            lines.forEach { line ->
                                Row(
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    line.forEachIndexed { charIdx, ch ->
                                        val charText = ch.toString()
                                        val waveDyPx = TextAnimationEngine.evaluateWaveLetterOffsetFraction(
                                            wavePhase,
                                            charIdx,
                                        ) * canvasSize.height
                                        Box(
                                            modifier = Modifier.graphicsLayer {
                                                translationY = waveDyPx
                                            },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            StyledStickerTextBlock(
                                                text = charText,
                                                fontFamily = fontFamily,
                                                fontSize = fontSize,
                                                fillColor = finalColor,
                                                strokeColor = Color(layer.strokeColorArgb),
                                                strokeWidth = layer.strokeWidth,
                                                hasShadow = layer.hasShadow,
                                                shadowColor = Color(layer.shadowColorArgb),
                                                glitchOffsetPx = eval.glitchOffsetPx,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        StyledStickerTextBlock(
                            text = eval.visibleText,
                            fontFamily = fontFamily,
                            fontSize = fontSize,
                            fillColor = finalColor,
                            strokeColor = Color(layer.strokeColorArgb),
                            strokeWidth = layer.strokeWidth,
                            hasShadow = layer.hasShadow,
                            shadowColor = Color(layer.shadowColorArgb),
                            glitchOffsetPx = eval.glitchOffsetPx,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StyledStickerTextBlock(
    text: String,
    fontFamily: FontFamily,
    fontSize: androidx.compose.ui.unit.TextUnit,
    fillColor: Color,
    strokeColor: Color,
    strokeWidth: Float,
    hasShadow: Boolean,
    shadowColor: Color,
    glitchOffsetPx: Float,
) {
    Box(contentAlignment = Alignment.Center) {
        if (abs(glitchOffsetPx) > 0.5f) {
            Text(
                text = text,
                fontFamily = fontFamily,
                fontSize = fontSize,
                color = Color.Cyan.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
                softWrap = false,
                modifier = Modifier.offset { IntOffset(-glitchOffsetPx.roundToInt(), 0) },
            )
            Text(
                text = text,
                fontFamily = fontFamily,
                fontSize = fontSize,
                color = Color.Red.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
                softWrap = false,
                modifier = Modifier.offset { IntOffset(glitchOffsetPx.roundToInt(), 0) },
            )
        }
        if (strokeWidth > 0.5f) {
            Text(
                text = text,
                fontFamily = fontFamily,
                fontSize = fontSize,
                textAlign = TextAlign.Center,
                softWrap = false,
                style = TextStyle(
                    color = strokeColor,
                    drawStyle = Stroke(
                        width = strokeWidth * 1.4f,
                        join = StrokeJoin.Round,
                    ),
                ),
            )
        }
        Text(
            text = text,
            fontFamily = fontFamily,
            fontSize = fontSize,
            textAlign = TextAlign.Center,
                softWrap = false,
            style = TextStyle(
                color = fillColor,
                shadow = if (hasShadow) {
                    Shadow(
                        color = shadowColor,
                        offset = Offset(3f, 3f),
                        blurRadius = 8f,
                    )
                } else null,
            ),
        )
    }
}

@Composable
private fun TextToolsPanel(
    textLayers: List<StickerTextLayer>,
    selectedLayer: StickerTextLayer?,
    fontFamilies: Map<String, FontFamily>,
    onAddText: () -> Unit,
    onSelectLayer: (String?) -> Unit,
    onDeleteSelected: () -> Unit,
    onUpdateSelected: ((StickerTextLayer) -> StickerTextLayer) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        ) {
            Button(
                onClick = onAddText,
                colors = ButtonDefaults.buttonColors(containerColor = MohCrimson),
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier.heightIn(min = 40.dp).testTag("add_text_button"),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.add_text), maxLines = 1, fontSize = 13.sp)
            }

            textLayers.forEachIndexed { idx, layer ->
                val isSel = layer.id == selectedLayer?.id
                FilterChip(
                    selected = isSel,
                    onClick = { onSelectLayer(layer.id) },
                    label = {
                        Text(
                            text = layer.text.ifBlank { "#${idx + 1}" },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 96.dp),
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MohCrimson.copy(alpha = 0.28f),
                        selectedLabelColor = MohWhite,
                        containerColor = MohElevatedSurface,
                        labelColor = MohSoftGray,
                    ),
                )
            }
        }

        if (selectedLayer == null) {
            Text(
                text = stringResource(R.string.no_text_selected),
                color = MohSoftGray,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(vertical = 12.dp),
            )
            return
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = selectedLayer.text,
                onValueChange = { txt -> onUpdateSelected { it.copy(text = txt) } },
                placeholder = { Text(stringResource(R.string.enter_text_hint)) },
                singleLine = false,
                maxLines = 3,
                colors = mohTextFieldColors(),
                modifier = Modifier.weight(1f).testTag("sticker_text_input"),
            )
            IconButton(
                onClick = onDeleteSelected,
                modifier = Modifier.testTag("delete_text_button"),
            ) {
                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete_text), tint = MohCrimson)
            }
        }

        // Stylish Font Carousel (14 bundled fonts)
        Text(stringResource(R.string.font_label), style = MaterialTheme.typography.titleMedium, color = MohWhite)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        ) {
            StickerFont.entries.forEach { font ->
                val selected = selectedLayer.fontId == font.id
                val fontFamily = fontFamilies[font.id] ?: FontFamily.Default
                Surface(
                    color = if (selected) MohCrimson.copy(alpha = 0.25f) else MohElevatedSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, if (selected) MohCrimson else MohBorderGray),
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onUpdateSelected { it.copy(fontId = font.id) } }
                        .testTag("font_option_${font.id}"),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = font.displayName,
                            fontFamily = fontFamily,
                            color = MohWhite,
                            fontSize = 15.sp,
                            maxLines = 1,
                        )
                        Text(
                            text = stringResource(font.categoryRes),
                            color = MohSoftGray,
                            fontSize = 10.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Text Color Swatches
        Text(stringResource(R.string.text_color_label), style = MaterialTheme.typography.titleMedium, color = MohWhite)
        ColorSwatchRow(
            selectedArgb = selectedLayer.colorArgb,
            onSelect = { argb -> onUpdateSelected { it.copy(colorArgb = argb) } },
        )

        // Outline Color & Width
        Text(stringResource(R.string.stroke_label), style = MaterialTheme.typography.titleMedium, color = MohWhite)
        ColorSwatchRow(
            selectedArgb = selectedLayer.strokeColorArgb,
            onSelect = { argb -> onUpdateSelected { it.copy(strokeColorArgb = argb) } },
        )
        Slider(
            value = selectedLayer.strokeWidth,
            onValueChange = { w -> onUpdateSelected { it.copy(strokeWidth = w) } },
            valueRange = 0f..18f,
            colors = SliderDefaults.colors(thumbColor = MohCrimson, activeTrackColor = MohCrimson),
        )

        // Drop Shadow Toggle & Color
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.shadow_label), style = MaterialTheme.typography.titleMedium, color = MohWhite)
            Switch(
                checked = selectedLayer.hasShadow,
                onCheckedChange = { on -> onUpdateSelected { it.copy(hasShadow = on) } },
                colors = SwitchDefaults.colors(checkedThumbColor = MohWhite, checkedTrackColor = MohCrimson),
            )
        }
        if (selectedLayer.hasShadow) {
            ColorSwatchRow(
                selectedArgb = selectedLayer.shadowColorArgb,
                onSelect = { argb -> onUpdateSelected { it.copy(shadowColorArgb = argb) } },
            )
        }
    }
}

@Composable
private fun ColorSwatchRow(
    selectedArgb: Long,
    onSelect: (Long) -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
    ) {
        STICKER_COLOR_SWATCHES.forEach { argb ->
            val selected = selectedArgb == argb
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(argb))
                    .border(
                        width = if (selected) 3.dp else 1.dp,
                        color = if (selected) MohCrimson else MohBorderGray,
                        shape = CircleShape,
                    )
                    .clickable { onSelect(argb) },
            )
        }
    }
}

@Composable
private fun AnimationsToolsPanel(
    selectedLayer: StickerTextLayer?,
    activeCategory: AnimationCategory,
    onSelectCategory: (AnimationCategory) -> Unit,
    onAddText: () -> Unit,
    onUpdateEntrance: (AnimationSpec) -> Unit,
    onUpdateLoop: (AnimationSpec) -> Unit,
    onUpdateExit: (AnimationSpec) -> Unit,
) {
    if (selectedLayer == null) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        ) {
            Text(stringResource(R.string.no_text_selected), color = MohSoftGray)
            Button(
                onClick = onAddText,
                colors = ButtonDefaults.buttonColors(containerColor = MohCrimson),
                shape = CircleShape,
            ) {
                Icon(Icons.Filled.Add, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.add_text), maxLines = 1)
            }
        }
        return
    }

    val currentSpec = when (activeCategory) {
        AnimationCategory.ENTRANCE -> selectedLayer.entranceAnim
        AnimationCategory.LOOP -> selectedLayer.loopAnim
        AnimationCategory.EXIT -> selectedLayer.exitAnim
    }
    val updateSpec: (AnimationSpec) -> Unit = when (activeCategory) {
        AnimationCategory.ENTRANCE -> onUpdateEntrance
        AnimationCategory.LOOP -> onUpdateLoop
        AnimationCategory.EXIT -> onUpdateExit
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Category Pills: Entrance / Loop / Exit (combinable!)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            AnimationCategory.entries.forEach { cat ->
                val isCatSelected = activeCategory == cat
                val catHasActive = when (cat) {
                    AnimationCategory.ENTRANCE -> selectedLayer.entranceAnim.type != TextAnimationType.NONE
                    AnimationCategory.LOOP -> selectedLayer.loopAnim.type != TextAnimationType.NONE
                    AnimationCategory.EXIT -> selectedLayer.exitAnim.type != TextAnimationType.NONE
                }
                Surface(
                    color = if (isCatSelected) MohCrimson else MohElevatedSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, if (catHasActive && !isCatSelected) MohCrimson else MohBorderGray),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectCategory(cat) }
                        .testTag("anim_cat_${cat.name.lowercase()}"),
                ) {
                    Text(
                        text = stringResource(cat.labelRes),
                        color = MohWhite,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                    )
                }
            }
        }

        // Animation Type Chips for selected category
        val options = remember(activeCategory) { TextAnimationType.forCategory(activeCategory) }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        ) {
            options.forEach { animType ->
                val isSelected = currentSpec.type == animType
                FilterChip(
                    selected = isSelected,
                    onClick = { updateSpec(currentSpec.copy(typeId = animType.id)) },
                    label = { Text(stringResource(animType.labelRes), maxLines = 1) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MohCrimson,
                        selectedLabelColor = MohWhite,
                        containerColor = MohElevatedSurface,
                        labelColor = MohSoftGray,
                    ),
                    modifier = Modifier.testTag("anim_option_${animType.id}"),
                )
            }
        }

        if (currentSpec.type != TextAnimationType.NONE) {
            // Speed, Duration, Delay, Loop Toggle
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "${stringResource(R.string.anim_speed)}: ${String.format("%.1fx", currentSpec.speed)}",
                    color = MohWhite,
                    fontSize = 13.sp,
                )
                Slider(
                    value = currentSpec.speed,
                    onValueChange = { updateSpec(currentSpec.copy(speed = it)) },
                    valueRange = 0.4f..2.5f,
                    colors = SliderDefaults.colors(thumbColor = MohCrimson, activeTrackColor = MohCrimson),
                )

                Text(
                    text = "${stringResource(R.string.anim_duration)}: ${String.format("%.1fs", currentSpec.durationSec)}",
                    color = MohWhite,
                    fontSize = 13.sp,
                )
                Slider(
                    value = currentSpec.durationSec,
                    onValueChange = { updateSpec(currentSpec.copy(durationSec = it)) },
                    valueRange = 0.3f..4.0f,
                    colors = SliderDefaults.colors(thumbColor = MohCrimson, activeTrackColor = MohCrimson),
                )

                Text(
                    text = "${stringResource(R.string.anim_delay)}: ${String.format("%.1fs", currentSpec.delaySec)}",
                    color = MohWhite,
                    fontSize = 13.sp,
                )
                Slider(
                    value = currentSpec.delaySec,
                    onValueChange = { updateSpec(currentSpec.copy(delaySec = it)) },
                    valueRange = 0.0f..3.0f,
                    colors = SliderDefaults.colors(thumbColor = MohCrimson, activeTrackColor = MohCrimson),
                )

                if (activeCategory == AnimationCategory.LOOP) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.anim_loop_toggle), color = MohWhite, fontSize = 14.sp)
                        Switch(
                            checked = currentSpec.loopEnabled,
                            onCheckedChange = { updateSpec(currentSpec.copy(loopEnabled = it)) },
                            colors = SwitchDefaults.colors(checkedThumbColor = MohWhite, checkedTrackColor = MohCrimson),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DurationToolsPanel(
    draft: StickerDraft,
    onChangeTrim: (Float) -> Unit,
    onChangeRange: (Float, Float) -> Unit,
    onFinished: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (draft.sourceDurationMs > 0L) {
            Text(
                text = stringResource(
                    R.string.video_trim_summary,
                    com.example.ui.components.formatSeconds(draft.trimStartSec),
                    com.example.ui.components.formatSeconds(draft.trimStartSec + draft.trimDurationSec),
                    draft.trimDurationSec.roundToInt(),
                ),
                color = MohWhite,
                style = MaterialTheme.typography.bodyMedium,
            )
            com.example.ui.components.TrimRangeSlider(
                totalSec = draft.sourceDurationMs / 1000f,
                startSec = draft.trimStartSec,
                durationSec = draft.trimDurationSec,
                onChange = onChangeRange,
                onFinished = onFinished,
            )
        } else {
            Text(
                text = stringResource(R.string.duration_limit, draft.trimDurationSec.roundToInt()),
                color = MohWhite,
                style = MaterialTheme.typography.bodyMedium,
            )
            Slider(
                value = draft.trimDurationSec,
                onValueChange = onChangeTrim,
                onValueChangeFinished = onFinished,
                valueRange = 1f..9.5f,
                colors = SliderDefaults.colors(thumbColor = MohCrimson, activeTrackColor = MohCrimson),
            )
        }
    }
}
