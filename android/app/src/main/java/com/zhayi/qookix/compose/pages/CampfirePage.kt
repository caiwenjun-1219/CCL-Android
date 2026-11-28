package com.zhayi.qookix.compose.pages

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.zhayi.qookix.R
import com.zhayi.qookix.campfire.CampfireBundled
import com.zhayi.qookix.compose.theme.QkSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.rememberCoroutineScope

/**
 * 「Campfire 联机」tab。
 *
 * Campfire Android 是独立应用（官方签名，随 CCL 内置），这里只负责：
 *   1. 告诉用户它是什么、为什么单独安装
 *   2. 未安装时一键把内置 APK 交给系统安装器
 *   3. 已安装时一键打开
 *
 * 不在 CCL 里重做房间界面 —— 邀请码、大厅、节点测速、EasyTier 组件都由上游维护，
 * 官方 APK 与桌面版同协议，重复实现只会两边不同步。
 */
@Composable
internal fun CampfirePage() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var installedVersion by remember { mutableStateOf(CampfireBundled.installedVersionName(context)) }
    var preparing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    // 从系统安装器返回后刷新「已安装」状态（安装完成 / 取消都要刷）
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                installedVersion = CampfireBundled.installedVersionName(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val sizeMb = remember {
        (CampfireBundled.bundledSizeBytes(context) / 1_000_000L).toInt().coerceAtLeast(1)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(QkSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(64.dp),
        ) {
            Icon(
                Icons.Filled.LocalFireDepartment,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(16.dp),
            )
        }
        Spacer(Modifier.height(QkSpacing.md))
        Text(
            text = stringResource(R.string.campfire_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(QkSpacing.xs))
        Text(
            text = stringResource(R.string.campfire_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = QkSpacing.xl),
        )
        Spacer(Modifier.height(QkSpacing.lg))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column(modifier = Modifier.padding(QkSpacing.lg)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (installedVersion != null) {
                                stringResource(R.string.campfire_installed_version, installedVersion ?: "")
                            } else {
                                stringResource(R.string.campfire_not_installed)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(QkSpacing.xxs))
                        Text(
                            text = if (installedVersion != null) {
                                stringResource(R.string.campfire_open_hint)
                            } else {
                                stringResource(R.string.campfire_bundled_hint, CampfireBundled.BUNDLED_VERSION, sizeMb)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(QkSpacing.md))
                    if (installedVersion != null) {
                        Button(onClick = {
                            if (!CampfireBundled.openIfInstalled(context)) {
                                error = context.getString(R.string.campfire_open_failed)
                            }
                        }) {
                            Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.campfire_open))
                        }
                    } else {
                        Button(
                            enabled = !preparing,
                            onClick = {
                                preparing = true
                                error = null
                                // 35MB 拷贝放到 IO 线程，安装器必须在主线程唤起
                                scope.launch {
                                    val apk = withContext(Dispatchers.IO) { CampfireBundled.prepare(context) }
                                    preparing = false
                                    error = if (apk == null) {
                                        context.getString(R.string.campfire_extract_failed)
                                    } else {
                                        CampfireBundled.installPrepared(context, apk)
                                    }
                                }
                            },
                        ) {
                            Icon(Icons.Filled.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(if (preparing) R.string.campfire_installing else R.string.campfire_install))
                        }
                    }
                }

                error?.let {
                    Spacer(Modifier.height(QkSpacing.sm))
                    Text(
                        text = stringResource(R.string.campfire_install_failed, it),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

        Spacer(Modifier.height(QkSpacing.lg))
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        ) {
            Column(
                modifier = Modifier.padding(QkSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(QkSpacing.xs),
            ) {
                Text(
                    text = stringResource(R.string.campfire_why_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.campfire_why_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(QkSpacing.lg))
        CclRoomHall()
        Spacer(Modifier.height(QkSpacing.xl))
    }
}

/**
 * CCL 房间大厅：只做「发现 + 复制房间码」。
 * 隧道与房间本身仍由 Campfire 负责，这里和桌面端共用同一个目录接口。
 */
@Composable
private fun CclRoomHall() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val account = remember { QookixAccount(context) }
    var rooms by remember { mutableStateOf<List<QookixFriendRoom>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var copied by remember { mutableStateOf<String?>(null) }

    fun load() {
        if (loading) return
        loading = true
        error = null
        scope.launch {
            try {
                rooms = account.friendRooms(1).rooms
            } catch (e: Throwable) {
                error = qookixErrorText(context, e)
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(Unit) { load() }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(QkSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(QkSpacing.xs),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.campfire_rooms_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { load() }, enabled = !loading) {
                    Text(stringResource(R.string.campfire_rooms_refresh))
                }
            }

            if (loading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            error?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (!loading && error == null && rooms.isEmpty()) {
                Text(
                    text = stringResource(R.string.campfire_rooms_login),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            rooms.forEach { room ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = room.title.ifBlank { room.code },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = context.getString(
                            R.string.campfire_rooms_meta,
                            room.owner.ifBlank { "CCL" },
                            room.players,
                            room.maxPlayers,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (room.version.isNotBlank()) {
                        Text(
                            text = context.getString(R.string.campfire_rooms_version, room.version),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (room.motd.isNotBlank()) {
                        Text(
                            text = room.motd,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = {
                            val manager = context.getSystemService(ClipboardManager::class.java)
                            manager?.setPrimaryClip(ClipData.newPlainText("Campfire room", room.code))
                            copied = room.code
                        }) {
                            Text(
                                if (copied == room.code) {
                                    stringResource(R.string.campfire_rooms_copied, room.code)
                                } else {
                                    stringResource(R.string.campfire_rooms_copy)
                                },
                            )
                        }
                        TextButton(onClick = { CampfireBundled.openIfInstalled(context) }) {
                            Text(stringResource(R.string.campfire_rooms_open))
                        }
                    }
                }
            }

            Text(
                text = stringResource(R.string.campfire_rooms_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
