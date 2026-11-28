package com.zhayi.qookix.compose.pages

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zhayi.qookix.R
import com.zhayi.qookix.compose.theme.QkSpacing

/**
 * EasyTier 社区公共节点（展示用）。
 *
 * 与桌面端 `packages/campfire-link/src/public-nodes.json` 是同一份数据 →
 * 源头是 qtet.cn 的 EasyTier 公共节点监控页：
 * https://info.qtet.cn/uptime/easytier
 *
 * 陶瓦联机底层就是 EasyTier，所以这些节点决定了「能不能互相发现 / 能不能中转」。
 * 节点由社区成员自愿提供，可能随时下线、限速、换地址 —— 界面上只做标注和跳转，
 * 不在本地硬编码任何「可用性」判断。
 */
internal data class EasyTierNode(
    val id: String,
    /** 提供方 */
    val provider: String,
    /** 出口线路，如「上海电信」 */
    val location: String,
    /** EasyTier peer URI */
    val url: String,
    val protocol: String,
    /** 是否允许中转转发 */
    val relay: Boolean = true,
    /** 提供方限速 */
    val limited: Boolean = false,
    /** 地址被打码（含 *），需加官方 QQ 群拿完整地址 */
    val masked: Boolean = false,
    val oversea: Boolean = false,
    val note: String? = null,
)

internal object EasyTierNodes {
    const val sourceUrl = "https://info.qtet.cn/uptime/easytier"
    const val sourceTitle = "EasyTier 公共节点监控（qtet.cn）"
    const val updated = "2026-11-25"

    /** EasyTier 官方 QQ 群 —— 打码地址只能在群里拿。 */
    val groups = listOf("949700262", "837676408", "957189589")

    val all: List<EasyTierNode> = listOf(
        EasyTierNode("sh-ct", "海波", "上海电信", "tcp://225284.xyz:11010", "tcp"),
        EasyTierNode("xm-ct", "为爱，唯爱", "厦门电信", "tcp://easytier.weiai.org.cn:11010", "tcp"),
        EasyTierNode("nc-ct", "Qicwken", "南昌电信家宽", "txt://net.qicwken.top", "txt"),
        EasyTierNode("cq-cm", "Just the Two of Us", "重庆移动跨网专线", "tcp://183.230.36.171:11010", "tcp"),
        EasyTierNode("zz-bgp", "宇智波.希", "枣庄 BGP", "udp://et.basd1.de:11010", "udp"),
        EasyTierNode(
            "sh-bgp", "夏夜", "上海 BGP", "tcp://et.sumnight.top:11010", "tcp",
            limited = true, note = "中转限速 500KB/s",
        ),
        EasyTierNode("cn-eo", "ChinoKou", "EdgeOne", "wss://et.chinokou.cn", "wss"),
        EasyTierNode("yn-cu", "凉城听暖", "云南联通", "https://et-public.lctn.site", "https"),
        EasyTierNode(
            "bj-volc", "Atomire", "北京火山云 / 阿里云 ESA",
            "wss://bja-etpbc.teleseon.cn", "wss", relay = false, note = "禁中转，仅直连",
        ),
        EasyTierNode(
            "volc-fxm", "饭小米", "火山云", "tcp://et1.f*s.top:11010", "tcp", masked = true,
        ),
        EasyTierNode(
            "us-ct", "海波", "美国 / 云南电信出口", "udp://us01.225284.xyz:11010", "udp",
            oversea = true,
        ),
        EasyTierNode(
            "intl-cf", "林然", "Cloudflare", "wss://et.xn--6kr850c.com", "wss", oversea = true,
        ),
        EasyTierNode(
            "intl-wk", "zkitefly", "海外", "https://etnode.zkitefly.eu.org/node2", "https",
            oversea = true, note = "来自 Campfire 上游节点表，未在 qtet 监控页列出",
        ),
    )
}

/**
 * 联机页顶部的「使用 EasyTier 公共节点」标注。
 *
 * 折叠态只占一行（横屏高度紧张，不能放卡片），点开是带节点明细的对话框。
 */
@Composable
internal fun EasyTierNodesNotice(
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showDetail by remember { mutableStateOf(false) }

    Surface(
        onClick = { showDetail = true },
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = QkSpacing.lg, vertical = 4.dp),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Outlined.Public,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.easy_tier_notice_title),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.easy_tier_notice_count, EasyTierNodes.all.size),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f),
                maxLines = 1,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = stringResource(R.string.easy_tier_notice_more),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1,
            )
        }
    }

    if (showDetail) {
        EasyTierNodesDialog(
            onOpenUrl = onOpenUrl,
            onDismiss = { showDetail = false },
        )
    }
}

@Composable
private fun EasyTierNodesDialog(
    onOpenUrl: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.easy_tier_notice_title),
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = stringResource(R.string.easy_tier_notice_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(QkSpacing.sm))
                EasyTierNodes.all.forEach { node ->
                    EasyTierNodeRow(node)
                    Spacer(Modifier.height(6.dp))
                }
                Spacer(Modifier.height(QkSpacing.xs))
                Text(
                    text = stringResource(
                        R.string.easy_tier_masked_hint,
                        EasyTierNodes.groups.joinToString(" / "),
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(
                        R.string.easy_tier_source,
                        EasyTierNodes.sourceTitle,
                        EasyTierNodes.updated,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onOpenUrl(EasyTierNodes.sourceUrl) }) {
                Text(stringResource(R.string.easy_tier_live_status))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.easy_tier_close))
            }
        },
    )
}

@Composable
private fun EasyTierNodeRow(node: EasyTierNode) {
    val relayTag = stringResource(
        if (node.relay) R.string.easy_tier_node_relay else R.string.easy_tier_node_no_relay,
    )
    val limitedTag = if (node.limited) stringResource(R.string.easy_tier_node_limited) else null
    val maskedTag = if (node.masked) stringResource(R.string.easy_tier_node_masked) else null
    val overseaTag = if (node.oversea) stringResource(R.string.easy_tier_node_oversea) else null
    val tags = listOfNotNull(relayTag, limitedTag, maskedTag, overseaTag)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = node.provider,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = " · ${node.location}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = node.protocol.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = node.url,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = tags.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = if (node.relay) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.tertiary
                },
                maxLines = 1,
            )
        }
    }
}
