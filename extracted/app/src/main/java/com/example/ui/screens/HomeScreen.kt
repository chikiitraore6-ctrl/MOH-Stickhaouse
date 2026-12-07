package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.StickerPack
import com.example.ui.components.CreateOrRenamePackDialog
import com.example.ui.components.PackReadyBadge
import com.example.ui.components.RenderedWebpImage
import com.example.ui.theme.BrandDisplayFont
import com.example.ui.theme.MohBlack
import com.example.ui.theme.MohBorderGray
import com.example.ui.theme.MohCardSurface
import com.example.ui.theme.MohCrimson
import com.example.ui.theme.MohElevatedSurface
import com.example.ui.theme.MohSoftGray
import com.example.ui.theme.MohWhite
import java.io.File

@Composable
fun HomeScreen(
    packs: List<StickerPack>,
    onCreatePack: (name: String, authorPrefix: String) -> Unit,
    onOpenPack: (packId: String) -> Unit,
    onRenamePack: (packId: String, name: String, authorPrefix: String) -> Unit,
    onDuplicatePack: (packId: String) -> Unit,
    onDeletePack: (packId: String) -> Unit,
    onAddToWhatsApp: (StickerPack) -> Unit,
    onSharePack: (StickerPack) -> Unit,
    onBackupSinglePack: (StickerPack) -> Unit,
    onOpenBackupRestore: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var packToRename by remember { mutableStateOf<StickerPack?>(null) }
    var packToDelete by remember { mutableStateOf<StickerPack?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MohBlack)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .padding(horizontal = 18.dp),
        ) {
            Spacer(Modifier.height(12.dp))

            // Brand Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_moh_logo_1796348855704),
                        contentDescription = stringResource(R.string.logo_cd),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, MohBorderGray, RoundedCornerShape(14.dp)),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.app_name),
                        fontFamily = BrandDisplayFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 23.sp,
                        color = MohWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenBackupRestore,
                        modifier = Modifier.testTag("home_backup_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Backup,
                            contentDescription = stringResource(R.string.backup_restore_title),
                            tint = MohWhite,
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("home_settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = stringResource(R.string.settings_title),
                            tint = MohWhite,
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            // Primary CTA: Create New Pack
            Button(
                onClick = { showCreateDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = MohCrimson),
                shape = RoundedCornerShape(22.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .testTag("create_pack_button"),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = MohWhite)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.create_new_pack),
                    style = MaterialTheme.typography.titleMedium,
                    color = MohWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(22.dp))

            Text(
                text = stringResource(R.string.my_packs),
                style = MaterialTheme.typography.titleMedium,
                color = MohSoftGray,
                modifier = Modifier.padding(bottom = 10.dp),
            )

            if (packs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        color = MohCardSurface,
                        shape = RoundedCornerShape(26.dp),
                        border = BorderStroke(1.dp, MohBorderGray),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 34.dp),
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_moh_logo_1796348855704),
                                contentDescription = null,
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(18.dp)),
                                contentScale = ContentScale.Crop,
                            )
                            Spacer(Modifier.height(16.dp))
                            Text(
                                text = stringResource(R.string.no_packs_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = MohWhite,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.no_packs_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MohSoftGray,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    items(packs, key = { it.id }) { pack ->
                        PackLibraryCard(
                            pack = pack,
                            onClick = { onOpenPack(pack.id) },
                            onRename = { packToRename = pack },
                            onDuplicate = { onDuplicatePack(pack.id) },
                            onDelete = { packToDelete = pack },
                            onAddToWhatsApp = { onAddToWhatsApp(pack) },
                            onShare = { onSharePack(pack) },
                            onBackup = { onBackupSinglePack(pack) },
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateOrRenamePackDialog(
            isRename = false,
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, authorPrefix ->
                showCreateDialog = false
                onCreatePack(name, authorPrefix)
            },
        )
    }

    packToRename?.let { target ->
        CreateOrRenamePackDialog(
            isRename = true,
            initialPackName = target.name,
            initialAuthorFull = target.author,
            onDismiss = { packToRename = null },
            onConfirm = { name, authorPrefix ->
                onRenamePack(target.id, name, authorPrefix)
                packToRename = null
            },
        )
    }

    packToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { packToDelete = null },
            containerColor = MohCardSurface,
            titleContentColor = MohWhite,
            textContentColor = MohSoftGray,
            title = { Text(target.name, style = MaterialTheme.typography.titleLarge) },
            text = { Text(stringResource(R.string.delete_pack_confirm)) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePack(target.id)
                        packToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MohCrimson),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(stringResource(R.string.delete), maxLines = 1)
                }
            },
            dismissButton = {
                TextButton(onClick = { packToDelete = null }) {
                    Text(stringResource(R.string.cancel), color = MohSoftGray, maxLines = 1)
                }
            },
        )
    }
}

@Composable
private fun PackLibraryCard(
    pack: StickerPack,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onAddToWhatsApp: () -> Unit,
    onShare: () -> Unit,
    onBackup: () -> Unit,
) {
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }
    val packDir = remember(pack.id) { File(context.filesDir, "packs/${pack.id}") }

    Surface(
        color = MohCardSurface,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, MohBorderGray),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
            .testTag("pack_card_${pack.id}"),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    val trayFile = File(packDir, pack.trayIconName)
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MohElevatedSurface)
                            .border(1.dp, MohBorderGray, RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (trayFile.exists()) {
                            RenderedWebpImage(
                                file = trayFile,
                                contentDescription = pack.name,
                                modifier = Modifier.fillMaxSize().padding(4.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = pack.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MohWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "${pack.author}  •  ${stringResource(R.string.stickers_count, pack.stickers.size)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MohSoftGray,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = null,
                            tint = MohSoftGray,
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = MohElevatedSurface,
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.rename), color = MohWhite) },
                            leadingIcon = { Icon(Icons.Filled.Edit, null, tint = MohWhite) },
                            onClick = {
                                menuExpanded = false
                                onRename()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.duplicate), color = MohWhite) },
                            leadingIcon = { Icon(Icons.Filled.ContentCopy, null, tint = MohWhite) },
                            onClick = {
                                menuExpanded = false
                                onDuplicate()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.backup_pack), color = MohWhite) },
                            leadingIcon = { Icon(Icons.Filled.Backup, null, tint = MohWhite) },
                            onClick = {
                                menuExpanded = false
                                onBackup()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.share_pack), color = MohWhite) },
                            leadingIcon = { Icon(Icons.Filled.Share, null, tint = MohWhite) },
                            onClick = {
                                menuExpanded = false
                                onShare()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.delete), color = MohCrimson) },
                            leadingIcon = { Icon(Icons.Filled.Delete, null, tint = MohCrimson) },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            },
                        )
                    }
                }
            }

            if (pack.stickers.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    pack.stickers.take(4).forEach { sticker ->
                        val webpFile = File(packDir, sticker.renderedWebpName)
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MohElevatedSurface)
                                .border(1.dp, MohBorderGray, RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (webpFile.exists()) {
                                RenderedWebpImage(
                                    file = webpFile,
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize().padding(4.dp),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                PackReadyBadge(isReady = pack.isReadyForWhatsApp, count = pack.stickers.size)
                if (pack.isReadyForWhatsApp) {
                    Button(
                        onClick = onAddToWhatsApp,
                        colors = ButtonDefaults.buttonColors(containerColor = MohCrimson),
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 36.dp),
                    ) {
                        Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.add_to_whatsapp),
                            style = MaterialTheme.typography.labelLarge,
                            fontSize = 12.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
