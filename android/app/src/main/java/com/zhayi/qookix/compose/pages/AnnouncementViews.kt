package com.zhayi.qookix.compose.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zhayi.qookix.R
import com.zhayi.qookix.compose.theme.QkSpacing

/**
 * 公告的级别配色：info 主色 / warn 次色 / critical 错误色。
 *
 * 卡片和弹窗共用一套，避免「卡片是红的、弹窗是蓝的」。
 */
private class AnnouncementPalette(
    val container: Color,
    val onContainer: Color,
    val accent: Color,
    val icon: ImageVector,
)

@Composable
private fun paletteOf(level: String): AnnouncementPalette {
    val scheme = MaterialTheme.colorScheme
    return when (level) {
        "critical" -> AnnouncementPalette(scheme.errorContainer, scheme.onErrorContainer, scheme.error, Icons.Filled.Error)
        "warn" -> AnnouncementPalette(scheme.secondaryContainer, scheme.onSecondaryContainer, scheme.secondary, Icons.Filled.Warning)
        else -> AnnouncementPalette(scheme.primaryContainer, scheme.onPrimaryContainer, scheme.primary, Icons.Filled.Info)
    }
}

/**
 * 公告列表：首页宽/窄两套布局共用，列表为空时什么都不画。
 */
@Composable
internal fun AnnouncementSection(
    items: List<AnnouncementUi>,
    onOpen: (AnnouncementUi) -> Unit,
    onDismiss: (String) -> Unit,
) {
    items.forEach { a ->
        AnnouncementCard(
            item = a,
            onOpen = { onOpen(a) },
            onDismiss = { onDismiss(a.id) },
        )
        Spacer(Modifier.height(QkSpacing.sm))
    }
}

/**
 * 云控公告卡片。
 *
 * 三条视觉规则：
 *   - 左侧 4dp 色条 + 图标表达级别，不靠文案区分
 *   - 正文最多 3 行，长公告靠「查看详情」跳外链，不在首页铺开
 *   - 右上角关闭只影响本机展示（云端公告仍然有效）
 */
@Composable
internal fun AnnouncementCard(
    item: AnnouncementUi,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = paletteOf(item.level)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = palette.container,
    ) {
        Row(modifier = Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(palette.accent),
            )
            Column(
                modifier = Modifier.padding(
                    start = QkSpacing.md,
                    end = QkSpacing.xxs,
                    top = QkSpacing.xs,
                    bottom = QkSpacing.xs,
                ),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(palette.icon, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        color = palette.onContainer,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = stringResource(R.string.common_close),
                            tint = palette.onContainer.copy(alpha = 0.7f),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                if (item.body.isNotBlank()) {
                    Text(
                        text = item.body,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.onContainer.copy(alpha = 0.85f),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(end = QkSpacing.sm),
                    )
                }
                if (item.url.isNotBlank()) {
                    TextButton(
                        onClick = onOpen,
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.announcement_detail),
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.accent,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 启动公告弹窗。
 *
 * 正文可滚动 —— 公告可能很长，截断成 3 行会让用户看不到重点。
 */
@Composable
fun AnnouncementDialog(
    item: AnnouncementUi,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = paletteOf(item.level)

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(palette.icon, contentDescription = null, tint = palette.accent) },
        title = {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = item.body.ifBlank { stringResource(R.string.announcement_popup_empty) },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.announcement_popup_ok), color = palette.accent)
            }
        },
        dismissButton = if (item.url.isNotBlank()) {
            {
                TextButton(onClick = onOpen) {
                    Text(stringResource(R.string.announcement_detail), color = palette.accent)
                }
            }
        } else {
            null
        },
        containerColor = palette.container,
        iconContentColor = palette.accent,
        titleContentColor = palette.onContainer,
        textContentColor = palette.onContainer.copy(alpha = 0.85f),
    )
}
