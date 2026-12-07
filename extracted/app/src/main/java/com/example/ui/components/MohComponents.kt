package com.example.ui.components

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Context
import androidx.compose.foundation.interaction.MutableInteractionSource
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.R
import com.example.backup.ParsedMohBackup
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.AppSettings
import com.example.model.AuthorFormatter
import com.example.ui.theme.BrandDisplayFont
import com.example.ui.theme.MohBlack
import com.example.ui.theme.MohBorderGray
import com.example.ui.theme.MohCardSurface
import com.example.ui.theme.MohCrimson
import com.example.ui.theme.MohElevatedSurface
import com.example.ui.theme.MohSoftGray
import com.example.ui.theme.MohSuccessGreen
import com.example.ui.theme.MohWhite
import java.io.File
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.delay

private object StickerImageLoaderHolder {
    @Volatile
    private var instance: ImageLoader? = null

    fun get(context: Context): ImageLoader {
        return instance ?: synchronized(this) {
            instance ?: ImageLoader.Builder(context.applicationContext)
                .components {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        add(ImageDecoderDecoder.Factory())
                    } else {
                        add(GifDecoder.Factory())
                    }
                }
                .build()
                .also { instance = it }
        }
    }
}

@Composable
fun rememberStickerImageLoader(): ImageLoader {
    val context = LocalContext.current
    return remember(context.applicationContext) {
        StickerImageLoaderHolder.get(context)
    }
}

@Composable
fun RenderedWebpImage(
    file: File,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
) {
    val imageLoader = rememberStickerImageLoader()
    val context = LocalContext.current
    val versionKey = "${file.absolutePath}_${file.lastModified()}_${file.length()}"
    AsyncImage(
        model = ImageRequest.Builder(context)
            .data(file)
            .memoryCacheKey(versionKey)
            .diskCachePolicy(CachePolicy.DISABLED)
            .crossfade(false)
            .build(),
        imageLoader = imageLoader,
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier,
    )
}

@Composable
fun MohSplashOverlay(
    visible: Boolean,
    onFinished: () -> Unit,
) {
    val logoAlpha = remember { Animatable(0f) }
    val logoScale = remember { Animatable(0.84f) }
    var showTitle by remember { mutableStateOf(false) }

    LaunchedEffect(visible) {
        if (visible) {
            logoAlpha.animateTo(1f, animationSpec = tween(550, easing = FastOutSlowInEasing))
            logoScale.animateTo(1f, animationSpec = tween(650, easing = FastOutSlowInEasing))
            showTitle = true
            delay(1050)
            onFinished()
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(420)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MohBlack),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_moh_logo_1796348855704),
                    contentDescription = stringResource(R.string.logo_cd),
                    modifier = Modifier
                        .size(164.dp)
                        .scale(logoScale.value)
                        .alpha(logoAlpha.value)
                        .clip(RoundedCornerShape(34.dp)),
                    contentScale = ContentScale.Crop,
                )
                Spacer(modifier = Modifier.height(22.dp))
                AnimatedVisibility(
                    visible = showTitle,
                    enter = fadeIn(tween(500)),
                ) {
                    Text(
                        text = stringResource(R.string.app_name),
                        fontFamily = BrandDisplayFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 30.sp,
                        color = MohWhite,
                        letterSpacing = 1.2.sp,
                    )
                }
            }
        }
    }
}

@Composable
fun CreateOrRenamePackDialog(
    isRename: Boolean,
    initialPackName: String = "",
    initialAuthorFull: String = "",
    onDismiss: () -> Unit,
    onConfirm: (packName: String, authorPrefix: String) -> Unit,
) {
    var packName by remember { mutableStateOf(initialPackName) }
    var authorPrefix by remember {
        mutableStateOf(AuthorFormatter.extractPrefix(initialAuthorFull))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MohCardSurface,
        titleContentColor = MohWhite,
        textContentColor = MohWhite,
        title = {
            Text(
                text = if (isRename) {
                    stringResource(R.string.rename)
                } else {
                    stringResource(R.string.create_new_pack)
                },
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = packName,
                    onValueChange = { packName = it },
                    label = { Text(stringResource(R.string.pack_name_label)) },
                    placeholder = { Text(stringResource(R.string.pack_name_hint)) },
                    singleLine = true,
                    colors = mohTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pack_name_input"),
                )
                OutlinedTextField(
                    value = authorPrefix,
                    onValueChange = { raw ->
                        // Allow editing only the part before "MOH"
                        val sanitized = raw.replace(Regex("\\s*MOH\\s*$", RegexOption.IGNORE_CASE), "")
                        authorPrefix = sanitized
                    },
                    label = { Text(stringResource(R.string.author_name_label)) },
                    placeholder = { Text(stringResource(R.string.author_name_hint)) },
                    singleLine = true,
                    suffix = {
                        Surface(
                            color = MohCrimson.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = AuthorFormatter.SUFFIX,
                                color = MohWhite,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    },
                    colors = mohTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("author_name_input"),
                )
                Text(
                    text = stringResource(R.string.author_suffix_info) +
                        " → ${AuthorFormatter.formatAuthor(authorPrefix)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MohSoftGray,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(packName.trim(), authorPrefix.trim()) },
                enabled = packName.isNotBlank() && authorPrefix.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = MohCrimson),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.testTag("confirm_pack_dialog_button"),
            ) {
                Text(
                    text = if (isRename) stringResource(R.string.save) else stringResource(R.string.create),
                    maxLines = 1,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel), color = MohSoftGray, maxLines = 1)
            }
        },
    )
}

@Composable
fun BackupRestoreDialog(
    onDismiss: () -> Unit,
    onBackupAll: () -> Unit,
    onRestoreFile: () -> Unit,
    onShareAutoBackup: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MohCardSurface,
        titleContentColor = MohWhite,
        title = {
            Text(
                text = stringResource(R.string.backup_restore_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        onDismiss()
                        onBackupAll()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MohCrimson),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("backup_all_button"),
                ) {
                    Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.backup_all_library),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onRestoreFile()
                    },
                    border = BorderStroke(1.dp, MohBorderGray),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("restore_file_button"),
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, tint = MohWhite, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.restore_from_file),
                        color = MohWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onShareAutoBackup()
                    },
                    border = BorderStroke(1.dp, MohBorderGray),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("share_mohpack_button"),
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, tint = MohWhite, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.share_mohpack_friend),
                        color = MohWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close), color = MohSoftGray, maxLines = 1)
            }
        },
    )
}

@Composable
fun RestoreModeDialog(
    parsed: ParsedMohBackup,
    onDismiss: () -> Unit,
    onConfirm: (replaceExisting: Boolean) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MohCardSurface,
        titleContentColor = MohWhite,
        title = {
            Text(
                text = stringResource(R.string.restore_mode_title, parsed.manifest.packs.size),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { onConfirm(false) },
                    colors = ButtonDefaults.buttonColors(containerColor = MohCrimson),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("restore_merge_button"),
                ) {
                    Text(stringResource(R.string.restore_merge), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = { onConfirm(true) },
                    border = BorderStroke(1.dp, MohBorderGray),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("restore_replace_button"),
                ) {
                    Text(stringResource(R.string.restore_replace), color = MohWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel), color = MohSoftGray, maxLines = 1)
            }
        },
    )
}

@Composable
fun SettingsDialog(
    settings: AppSettings,
    onSelectLanguage: (AppLanguage) -> Unit,
    onToggleAutoBackup: (Boolean) -> Unit,
    onShareAutoBackup: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MohCardSurface,
        titleContentColor = MohWhite,
        title = {
            Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    text = stringResource(R.string.language_label),
                    style = MaterialTheme.typography.titleMedium,
                    color = MohWhite,
                )
                Column {
                    listOf(
                        AppLanguage.SYSTEM to R.string.language_system,
                        AppLanguage.FR to R.string.language_fr,
                        AppLanguage.EN to R.string.language_en,
                    ).forEach { (lang, labelRes) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectLanguage(lang) }
                                .padding(vertical = 6.dp, horizontal = 4.dp)
                                .testTag("lang_option_${lang.code}"),
                        ) {
                            RadioButton(
                                selected = settings.language == lang,
                                onClick = { onSelectLanguage(lang) },
                                colors = RadioButtonDefaults.colors(selectedColor = MohCrimson),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(labelRes), color = MohWhite)
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(MohBorderGray),
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = stringResource(R.string.auto_backup_label),
                            style = MaterialTheme.typography.titleMedium,
                            color = MohWhite,
                        )
                        Text(
                            text = stringResource(R.string.auto_backup_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MohSoftGray,
                        )
                    }
                    Switch(
                        checked = settings.autoBackupEnabled,
                        onCheckedChange = onToggleAutoBackup,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MohWhite,
                            checkedTrackColor = MohCrimson,
                        ),
                        modifier = Modifier.testTag("auto_backup_switch"),
                    )
                }

                val lastLabel = if (settings.lastAutoBackupAt > 0L) {
                    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                        .format(Date(settings.lastAutoBackupAt))
                } else {
                    stringResource(R.string.auto_backup_never)
                }
                Text(
                    text = stringResource(R.string.auto_backup_last, lastLabel),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MohSoftGray,
                )

                if (settings.lastAutoBackupAt > 0L) {
                    OutlinedButton(
                        onClick = onShareAutoBackup,
                        border = BorderStroke(1.dp, MohBorderGray),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, tint = MohWhite, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.share_auto_backup), color = MohWhite, maxLines = 1)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = MohCrimson),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(stringResource(R.string.close), maxLines = 1)
            }
        },
    )
}

@Composable
fun BusyOverlay(text: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MohBlack.copy(alpha = 0.78f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {},
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = MohCardSurface,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, MohBorderGray),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp),
            ) {
                CircularProgressIndicator(color = MohCrimson)
                Spacer(Modifier.height(16.dp))
                Text(text = text, color = MohWhite, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
fun mohTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = MohWhite,
    unfocusedTextColor = MohWhite,
    focusedBorderColor = MohCrimson,
    unfocusedBorderColor = MohBorderGray,
    focusedLabelColor = MohCrimson,
    unfocusedLabelColor = MohSoftGray,
    cursorColor = MohCrimson,
    focusedContainerColor = MohElevatedSurface,
    unfocusedContainerColor = MohElevatedSurface,
)

@Composable
fun PackReadyBadge(isReady: Boolean, count: Int) {
    val bg = if (isReady) MohSuccessGreen.copy(alpha = 0.16f) else MohBorderGray.copy(alpha = 0.55f)
    val fg = if (isReady) MohSuccessGreen else MohSoftGray
    Surface(
        color = bg,
        shape = CircleShape,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            if (isReady) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = if (isReady) {
                    stringResource(R.string.pack_ready)
                } else {
                    stringResource(R.string.pack_need_more, count)
                },
                color = fg,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun BitmapThumbnail(bitmap: Bitmap, modifier: Modifier = Modifier) {
    Image(
        bitmap = bitmap.asImageBitmap(),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier,
    )
}
