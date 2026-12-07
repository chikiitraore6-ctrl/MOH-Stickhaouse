package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.media.AnimatedWebpMuxer
import com.example.model.StickerItem
import com.example.model.StickerPack
import com.example.ui.components.RenderedWebpImage
import com.example.ui.theme.MohBlack
import com.example.ui.theme.MohBorderGray
import com.example.ui.theme.MohCardSurface
import com.example.ui.theme.MohCrimson
import com.example.ui.theme.MohSoftGray
import com.example.ui.theme.MohSuccessGreen
import com.example.ui.theme.MohWhite
import java.io.File
import kotlin.math.roundToInt

@Composable
fun ChatPreviewScreen(
    pack: StickerPack,
    sticker: StickerItem,
    onModify: () -> Unit,
    onValidate: () -> Unit,
) {
    val context = LocalContext.current
    var isDarkChat by remember { mutableStateOf(true) }

    val packDir = remember(pack.id) { File(context.filesDir, "packs/${pack.id}") }
    val webpFile = remember(sticker.id, sticker.renderedWebpName) {
        File(packDir, sticker.renderedWebpName)
    }

    val chatBg = if (isDarkChat) Color(0xFF0B141A) else Color(0xFFEFEAE2)
    val headerBg = if (isDarkChat) Color(0xFF202C33) else Color(0xFF008069)
    val receivedBubbleBg = if (isDarkChat) Color(0xFF202C33) else Color(0xFFFFFFFF)
    val sentBubbleBg = if (isDarkChat) Color(0xFF005C4B) else Color(0xFFD9FDD3)
    val bubbleTextColor = if (isDarkChat) Color(0xFFE9EDEF) else Color(0xFF111B21)
    val timestampColor = if (isDarkChat) Color(0xFF8696A0) else Color(0xFF667781)

    val maxLimitBytes = if (sticker.isAnimated) {
        AnimatedWebpMuxer.MAX_ANIMATED_BYTES
    } else {
        AnimatedWebpMuxer.MAX_STATIC_BYTES
    }
    val sizeKb = (sticker.fileSizeBytes / 1024.0).roundToInt().coerceAtLeast(1)
    val limitKb = maxLimitBytes / 1024
    val isWithinLimit = sticker.fileSizeBytes <= maxLimitBytes

    Scaffold(
        containerColor = MohBlack,
        topBar = {
            Surface(
                color = headerBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                ) {
                    IconButton(onClick = onModify) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                            tint = Color.White,
                        )
                    }
                    Column(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                        Text(
                            text = pack.name,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${pack.author} • ${stringResource(R.string.chat_preview_title)}",
                            color = Color.White.copy(alpha = 0.8f),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    // Light / Dark chat background toggle
                    Surface(
                        color = Color.Black.copy(alpha = 0.25f),
                        shape = CircleShape,
                        modifier = Modifier.testTag("chat_theme_toggle"),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { isDarkChat = false },
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.LightMode,
                                    contentDescription = stringResource(R.string.theme_light),
                                    tint = if (!isDarkChat) Color.Yellow else Color.White.copy(alpha = 0.55f),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = { isDarkChat = true },
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DarkMode,
                                    contentDescription = stringResource(R.string.theme_dark),
                                    tint = if (isDarkChat) Color.White else Color.White.copy(alpha = 0.55f),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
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
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    OutlinedButton(
                        onClick = onModify,
                        border = BorderStroke(1.dp, MohBorderGray),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("preview_modify_button"),
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null, tint = MohWhite, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.modify), color = MohWhite, maxLines = 1)
                    }
                    Button(
                        onClick = onValidate,
                        colors = ButtonDefaults.buttonColors(containerColor = MohCrimson),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("preview_validate_button"),
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.validate), maxLines = 1)
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(chatBg)
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .padding(horizontal = 16.dp, vertical = 18.dp),
            ) {
                // File Weight & Dimensions Card
                Surface(
                    color = MohCardSurface.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MohBorderGray),
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Surface(
                            color = if (sticker.isAnimated) MohCrimson else MohBorderGray,
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = stringResource(
                                    if (sticker.isAnimated) R.string.animated_badge else R.string.static_badge
                                ),
                                color = MohWhite,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                        Text(
                            text = stringResource(R.string.file_size_kb, sizeKb, limitKb),
                            color = if (isWithinLimit) MohSuccessGreen else MohCrimson,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                        )
                        Text(
                            text = "• ${stringResource(R.string.dimensions_info)}",
                            color = MohSoftGray,
                            fontSize = 12.sp,
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))

                // Received Chat Bubble
                Surface(
                    color = receivedBubbleBg,
                    shape = RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 16.dp),
                    shadowElevation = 2.dp,
                    modifier = Modifier.align(Alignment.Start),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text(
                            text = stringResource(R.string.sample_msg_received),
                            color = bubbleTextColor,
                            fontSize = 15.sp,
                        )
                        Text(
                            text = "17:42",
                            color = timestampColor,
                            fontSize = 11.sp,
                            modifier = Modifier.align(Alignment.End),
                        )
                    }
                }

                // Sent Text Bubble
                Surface(
                    color = sentBubbleBg,
                    shape = RoundedCornerShape(topStart = 16.dp, topEnd = 4.dp, bottomEnd = 16.dp, bottomStart = 16.dp),
                    shadowElevation = 2.dp,
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text(
                            text = stringResource(R.string.sample_msg_sent),
                            color = bubbleTextColor,
                            fontSize = 15.sp,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.align(Alignment.End),
                        ) {
                            Text("17:43", color = timestampColor, fontSize = 11.sp)
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Filled.DoneAll,
                                contentDescription = null,
                                tint = Color(0xFF53BDEB),
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }

                // Actual Sticker at Real WhatsApp Chat Size (approx 168dp)
                Column(
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Box(
                        modifier = Modifier
                            .size(172.dp)
                            .clip(RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (webpFile.exists()) {
                            RenderedWebpImage(
                                file = webpFile,
                                contentDescription = stringResource(R.string.chat_preview_title),
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.35f),
                            shape = CircleShape,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                Text("17:43", color = Color.White, fontSize = 11.sp)
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Filled.DoneAll,
                                    contentDescription = null,
                                    tint = Color(0xFF53BDEB),
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
