package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.R
import com.example.model.StickerItem
import com.example.model.StickerPack
import com.example.ui.components.CreateOrRenamePackDialog
import com.example.ui.components.PackReadyBadge
import com.example.ui.components.RenderedWebpImage
import com.example.ui.theme.MohBlack
import com.example.ui.theme.MohBorderGray
import com.example.ui.theme.MohCardSurface
import com.example.ui.theme.MohCrimson
import com.example.ui.theme.MohElevatedSurface
import com.example.ui.theme.MohSoftGray
import com.example.ui.theme.MohWhite
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PackEditorScreen(
    pack: StickerPack,
    onBack: () -> Unit,
    onRenamePack: (name: String, authorPrefix: String) -> Unit,
    onImportUriIntoSlot: (slotIndex: Int, uri: Uri) -> Unit,
    onOpenStickerStudio: (stickerId: String) -> Unit,
    onOpenChatPreview: (stickerId: String) -> Unit,
    onDeleteSticker: (StickerItem) -> Unit,
    onSetAsTrayIcon: (StickerItem) -> Unit,
    onUpdateTrayIconUri: (Uri) -> Unit,
    onAddToWhatsApp: () -> Unit,
    onSharePack: () -> Unit,
    onBackupPack: () -> Unit,
    onShowError: (Int) -> Unit,
) {
    val context = LocalContext.current
    val packDir = remember(pack.id) { File(context.filesDir, "packs/${pack.id}") }

    var activeSlotIndex by remember { mutableIntStateOf(0) }
    var showSourceSheet by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var pendingCameraAction by remember { mutableStateOf<String?>(null) } // "photo" or "video"
    var cameraTempUri by remember { mutableStateOf<Uri?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onImportUriIntoSlot(activeSlotIndex, uri)
        }
    }

    val allFilesLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportUriIntoSlot(activeSlotIndex, uri)
        }
    }

    val trayPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onUpdateTrayIconUri(uri)
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = cameraTempUri
        if (success && uri != null) {
            onImportUriIntoSlot(activeSlotIndex, uri)
        }
    }

    val captureVideoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CaptureVideo()
    ) { success ->
        val uri = cameraTempUri
        if (success && uri != null) {
            onImportUriIntoSlot(activeSlotIndex, uri)
        }
    }

    fun launchCamera(mode: String) {
        val camDir = File(context.cacheDir, "camera").apply { mkdirs() }
        val ext = if (mode == "video") "mp4" else "jpg"
        val file = File(camDir, "cap_${System.currentTimeMillis()}.$ext")
        val uri = FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.fileprovider", file)
        cameraTempUri = uri
        if (mode == "video") {
            captureVideoLauncher.launch(uri)
        } else {
            takePictureLauncher.launch(uri)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val mode = pendingCameraAction
        pendingCameraAction = null
        if (granted && mode != null) {
            launchCamera(mode)
        } else if (!granted) {
            onShowError(R.string.camera_permission_denied)
        }
    }

    fun requestCameraAndLaunch(mode: String) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            launchCamera(mode)
        } else {
            pendingCameraAction = mode
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Scaffold(
        containerColor = MohBlack,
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
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("pack_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                            tint = MohWhite,
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showRenameDialog = true }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = pack.name,
                            style = MaterialTheme.typography.titleLarge,
                            color = MohWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${pack.author} • ${stringResource(R.string.stickers_count, pack.stickers.size)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MohSoftGray,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = { showRenameDialog = true }) {
                        Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.rename), tint = MohSoftGray)
                    }
                }
            }
        },
        bottomBar = {
            Surface(
                color = MohCardSurface,
                border = BorderStroke(1.dp, MohBorderGray),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    OutlinedButton(
                        onClick = onBackupPack,
                        border = BorderStroke(1.dp, MohBorderGray),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("pack_backup_button"),
                    ) {
                        Icon(Icons.Filled.Backup, contentDescription = stringResource(R.string.backup_pack), tint = MohWhite, modifier = Modifier.size(18.dp))
                    }
                    OutlinedButton(
                        onClick = onSharePack,
                        enabled = pack.stickers.isNotEmpty(),
                        border = BorderStroke(1.dp, MohBorderGray),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("pack_share_button"),
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.share_pack), tint = MohWhite, modifier = Modifier.size(18.dp))
                    }
                    Button(
                        onClick = onAddToWhatsApp,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (pack.isReadyForWhatsApp) MohCrimson else MohElevatedSurface,
                        ),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("add_to_whatsapp_button"),
                    ) {
                        Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.add_to_whatsapp),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            val columns = if (maxWidth >= 600.dp) 5 else 3
            val stickerBySlot = remember(pack.stickers) {
                pack.stickers.associateBy { it.slotIndex }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 16.dp),
            ) {
                // Tray Icon Header Card
                Surface(
                    color = MohCardSurface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MohBorderGray),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                trayPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                            .padding(12.dp)
                            .testTag("tray_icon_row"),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val trayFile = File(packDir, pack.trayIconName)
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MohElevatedSurface)
                                    .border(1.dp, MohBorderGray, RoundedCornerShape(14.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (trayFile.exists()) {
                                    RenderedWebpImage(
                                        file = trayFile,
                                        contentDescription = stringResource(R.string.tray_icon_label),
                                        modifier = Modifier.fillMaxSize().padding(4.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.tray_icon_label),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MohWhite,
                                )
                                Text(
                                    text = stringResource(R.string.change_tray_icon),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MohCrimson,
                                )
                            }
                        }
                        PackReadyBadge(isReady = pack.isReadyForWhatsApp, count = pack.stickers.size)
                    }
                }

                // 30-Slot Grid
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 20.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    items(30, key = { it }) { slotIndex ->
                        val sticker = stickerBySlot[slotIndex]
                        if (sticker == null) {
                            EmptyStickerSlot(
                                slotIndex = slotIndex,
                                onClick = {
                                    activeSlotIndex = slotIndex
                                    showSourceSheet = true
                                },
                            )
                        } else {
                            FilledStickerSlot(
                                sticker = sticker,
                                webpFile = File(packDir, sticker.renderedWebpName),
                                onClick = { onOpenStickerStudio(sticker.id) },
                                onPreviewChat = { onOpenChatPreview(sticker.id) },
                                onSetAsTray = { onSetAsTrayIcon(sticker) },
                                onDelete = { onDeleteSticker(sticker) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSourceSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSourceSheet = false },
            containerColor = MohCardSurface,
            contentColor = MohWhite,
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Text(
                    text = stringResource(R.string.choose_source),
                    style = MaterialTheme.typography.titleLarge,
                    color = MohWhite,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
                SourceOptionRow(
                    icon = Icons.Filled.PhotoLibrary,
                    label = stringResource(R.string.source_gallery),
                    testTag = "source_gallery_option",
                    onClick = {
                        showSourceSheet = false
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    },
                )
                SourceOptionRow(
                    icon = Icons.Filled.FolderOpen,
                    label = stringResource(R.string.source_all_files),
                    testTag = "source_files_option",
                    onClick = {
                        showSourceSheet = false
                        allFilesLauncher.launch(arrayOf("image/*", "video/*"))
                    },
                )
                SourceOptionRow(
                    icon = Icons.Filled.CameraAlt,
                    label = stringResource(R.string.source_camera_photo),
                    testTag = "source_camera_photo_option",
                    onClick = {
                        showSourceSheet = false
                        requestCameraAndLaunch("photo")
                    },
                )
                SourceOptionRow(
                    icon = Icons.Filled.Videocam,
                    label = stringResource(R.string.source_camera_video),
                    testTag = "source_camera_video_option",
                    onClick = {
                        showSourceSheet = false
                        requestCameraAndLaunch("video")
                    },
                )
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    if (showRenameDialog) {
        CreateOrRenamePackDialog(
            isRename = true,
            initialPackName = pack.name,
            initialAuthorFull = pack.author,
            onDismiss = { showRenameDialog = false },
            onConfirm = { newName, newAuthor ->
                showRenameDialog = false
                onRenamePack(newName, newAuthor)
            },
        )
    }
}

@Composable
private fun EmptyStickerSlot(
    slotIndex: Int,
    onClick: () -> Unit,
) {
    Surface(
        color = MohCardSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MohBorderGray),
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("empty_slot_$slotIndex"),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.empty_slot_cd, slotIndex + 1),
                    tint = MohSoftGray,
                    modifier = Modifier.size(26.dp),
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${slotIndex + 1}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MohSoftGray.copy(alpha = 0.7f),
                )
            }
        }
    }
}

@Composable
private fun FilledStickerSlot(
    sticker: StickerItem,
    webpFile: File,
    onClick: () -> Unit,
    onPreviewChat: () -> Unit,
    onSetAsTray: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        color = MohElevatedSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MohBorderGray),
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("filled_slot_${sticker.slotIndex}"),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (webpFile.exists()) {
                RenderedWebpImage(
                    file = webpFile,
                    contentDescription = stringResource(R.string.sticker_slot_cd, sticker.slotIndex + 1),
                    modifier = Modifier.fillMaxSize().padding(6.dp),
                )
            }

            // Badges (Animated)
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp),
            ) {
                if (sticker.isAnimated) {
                    Surface(
                        color = MohCrimson.copy(alpha = 0.9f),
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = "GIF",
                            color = MohWhite,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                }
            }

            // Context menu button
            Box(modifier = Modifier.align(Alignment.TopEnd)) {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = null,
                        tint = MohWhite,
                        modifier = Modifier.size(16.dp),
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = MohElevatedSurface,
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.edit_sticker), color = MohWhite) },
                        leadingIcon = { Icon(Icons.Filled.Edit, null, tint = MohWhite) },
                        onClick = {
                            menuExpanded = false
                            onClick()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.preview_in_chat), color = MohWhite) },
                        leadingIcon = { Icon(Icons.Filled.Chat, null, tint = MohWhite) },
                        onClick = {
                            menuExpanded = false
                            onPreviewChat()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.set_as_tray), color = MohWhite) },
                        leadingIcon = { Icon(Icons.Filled.Image, null, tint = MohWhite) },
                        onClick = {
                            menuExpanded = false
                            onSetAsTray()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.delete_sticker), color = MohCrimson) },
                        leadingIcon = { Icon(Icons.Filled.Delete, null, tint = MohCrimson) },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SourceOptionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        color = MohElevatedSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MohBorderGray),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Icon(icon, contentDescription = null, tint = MohCrimson)
            Spacer(Modifier.width(14.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = MohWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
