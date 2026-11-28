package com.zhayi.qookix.compose.pages

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.SubcomposeAsyncImage
import com.zhayi.qookix.R
import com.zhayi.qookix.compose.bridge.QookixApi
import com.zhayi.qookix.compose.bridge.friendlyError
import org.json.JSONObject

private const val CCL_YGGDRASIL = "https://zh.ccl.caiwenjun.top/api/yggdrasil"

/** 登录对话框里可选的认证服务器。 */
private enum class SkinServer(val root: String) {
    LittleSkin("https://littleskin.cn/api/yggdrasil"),
    Ccl(CCL_YGGDRASIL),
    Custom(""),
}
private const val LOGIN_PREFS = "qookix_ui"
private const val PREF_REMEMBER = "littleskin_remember"
private const val PREF_USERNAME = "littleskin_username"

private val BrandBlue = Color(0xFF1C6CE0)
private val BrandBlueLight = Color(0xFF63B3FF)

@Composable
internal fun SkinServerLoginDialog(
    api: QookixApi,
    onDismiss: () -> Unit,
    onAdded: (String) -> Unit,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val prefs = remember { context.getSharedPreferences(LOGIN_PREFS, Context.MODE_PRIVATE) }

    var server by remember { mutableStateOf(SkinServer.LittleSkin) }
    var customRoot by remember { mutableStateOf("") }
    var login by remember { mutableStateOf(prefs.getString(PREF_USERNAME, "").orEmpty()) }
    var password by remember { mutableStateOf("") }
    var remember by remember { mutableStateOf(prefs.getBoolean(PREF_REMEMBER, true)) }
    var showPassword by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<JSONObject?>(null) }
    var chosen by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val root = if (server == SkinServer.Custom) customRoot.trim() else server.root
    val origin = remember(root) {
        runCatching {
            val uri = android.net.Uri.parse(root)
            val scheme = uri.scheme ?: return@runCatching null
            val authority = uri.encodedAuthority ?: return@runCatching null
            "$scheme://$authority"
        }.getOrNull()
    }

    fun rememberAccount() {
        prefs.edit().apply {
            putBoolean(PREF_REMEMBER, remember)
            if (remember && login.isNotBlank()) {
                putString(PREF_USERNAME, login.trim())
            } else {
                remove(PREF_USERNAME)
            }
        }.apply()
    }

    fun selectServer(next: SkinServer) {
        if (server == next) return
        server = next
        password = ""
        error = null
    }

    fun dismiss() {
        if (loading) return
        pending?.optString("loginId")?.let { id ->
            api.call("yggdrasil_cancel_login", JSONObject().put("loginId", id)) {}
        }
        onDismiss()
    }

    fun complete(result: Result<JSONObject>) {
        loading = false
        result.fold(
            onSuccess = { response ->
                val accountId = response.optString("accountId")
                if (accountId.isNotBlank()) {
                    rememberAccount()
                    pending = null
                    onDismiss()
                    onAdded(accountId)
                } else {
                    chosen = null
                    pending = response
                }
            },
            onFailure = {
                pending = null
                error = friendlyError(context, it)
            },
        )
    }

    val selection = pending
    val profiles = remember(selection) {
        selection?.optJSONArray("profiles")?.let { array ->
            (0 until array.length()).map { array.getJSONObject(it) }
        }.orEmpty()
    }
    val selectedId = chosen ?: profiles.firstOrNull()?.optString("id")

    AlertDialog(
        onDismissRequest = ::dismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.linearGradient(listOf(BrandBlueLight, BrandBlue))),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (server == SkinServer.Ccl) "C" else "LS",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = stringResource(
                            when (server) {
                                SkinServer.Ccl -> R.string.account_ccl_brand
                                SkinServer.Custom -> R.string.account_add_skin_server
                                SkinServer.LittleSkin -> R.string.account_littleskin_brand
                            },
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(
                            if (server == SkinServer.Ccl) R.string.account_ccl_subtitle else R.string.account_littleskin_subtitle,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        text = {
            Column(
                Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (selection == null) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = server == SkinServer.LittleSkin,
                            onClick = { selectServer(SkinServer.LittleSkin) },
                            label = { Text(stringResource(R.string.account_skin_server_littleskin)) },
                            enabled = !loading,
                        )
                        FilterChip(
                            selected = server == SkinServer.Ccl,
                            onClick = { selectServer(SkinServer.Ccl) },
                            label = { Text(stringResource(R.string.account_skin_server_ccl)) },
                            enabled = !loading,
                        )
                        FilterChip(
                            selected = server == SkinServer.Custom,
                            onClick = { selectServer(SkinServer.Custom) },
                            label = { Text(stringResource(R.string.account_skin_server_custom)) },
                            enabled = !loading,
                        )
                    }
                    if (server == SkinServer.Custom) {
                        OutlinedTextField(
                            value = customRoot,
                            onValueChange = { customRoot = it },
                            label = { Text(stringResource(R.string.account_skin_server_url)) },
                            singleLine = true,
                            enabled = !loading,
                            modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        )
                    }
                    OutlinedTextField(
                        value = login,
                        onValueChange = {
                            login = it
                            error = null
                        },
                        label = { Text(stringResource(R.string.account_skin_server_username)) },
                        singleLine = true,
                        enabled = !loading,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            error = null
                        },
                        label = { Text(stringResource(R.string.account_skin_server_password)) },
                        singleLine = true,
                        enabled = !loading,
                        modifier = Modifier.fillMaxWidth(),
                        visualTransformation = if (showPassword) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(
                                enabled = !loading,
                                onClick = { showPassword = !showPassword },
                            ) {
                                Icon(
                                    imageVector = if (showPassword) {
                                        Icons.Filled.VisibilityOff
                                    } else {
                                        Icons.Filled.Visibility
                                    },
                                    contentDescription = null,
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                    if (server == SkinServer.Ccl) {
                        Text(
                            text = stringResource(R.string.account_ccl_login_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = remember,
                            onCheckedChange = { remember = it },
                            enabled = !loading,
                        )
                        Text(
                            text = stringResource(R.string.account_littleskin_remember),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.clickable(enabled = !loading) { remember = !remember },
                        )
                    }
                    if (server != SkinServer.Custom && origin != null) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            LinkText(stringResource(R.string.account_littleskin_register)) {
                                uriHandler.openUri(if (server == SkinServer.Ccl) origin else "$origin/auth/register")
                            }
                            if (server != SkinServer.Ccl) {
                                LinkText(stringResource(R.string.account_littleskin_forgot)) {
                                    uriHandler.openUri("$origin/auth/forgot")
                                }
                            }
                            LinkText(stringResource(R.string.account_littleskin_website)) {
                                uriHandler.openUri(origin)
                            }
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.account_skin_server_profiles),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    if (profiles.isEmpty()) {
                        Text(
                            text = stringResource(R.string.account_littleskin_no_character),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        LinkText(stringResource(R.string.account_littleskin_create_character)) {
                            uriHandler.openUri(origin ?: "https://littleskin.cn")
                        }
                    }
                    profiles.forEach { profile ->
                        val id = profile.optString("id")
                        val name = profile.optString("name")
                        ProfileRow(
                            name = name,
                            avatarUrl = origin?.let {
                                "$it/avatar/player/${android.net.Uri.encode(name)}?size=64"
                            },
                            selected = id == selectedId,
                            enabled = !loading,
                            onClick = { chosen = id },
                        )
                    }
                }
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            if (selection == null) {
                TextButton(
                    enabled = !loading &&
                        root.isNotBlank() &&
                        login.isNotBlank() &&
                        password.isNotEmpty(),
                    onClick = {
                        loading = true
                        error = null
                        val args = JSONObject().put("root", root).put("login", login).put("password", password)
                        password = ""
                        api.callObj("yggdrasil_login", args, ::complete)
                    },
                ) { Text(stringResource(R.string.account_skin_server_sign_in)) }
            } else if (profiles.isNotEmpty()) {
                TextButton(
                    enabled = !loading && !selectedId.isNullOrBlank(),
                    onClick = {
                        loading = true
                        val args = JSONObject()
                            .put("loginId", selection.getString("loginId"))
                            .put("profileId", selectedId)
                        api.callObj("yggdrasil_select_profile", args, ::complete)
                    },
                ) { Text(stringResource(R.string.account_skin_server_use_profile)) }
            }
        },
        dismissButton = {
            TextButton(onClick = ::dismiss, enabled = !loading) {
                Text(stringResource(R.string.account_cancel))
            }
        },
    )
}

@Composable
private fun LinkText(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
    )
}

@Composable
private fun ProfileRow(
    name: String,
    avatarUrl: String?,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    val outline = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
    }
    val background = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(background)
            .border(1.dp, outline, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(BrandBlue.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = name.take(1).uppercase(),
                color = BrandBlue,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall,
            )
            if (!avatarUrl.isNullOrBlank()) {
                SubcomposeAsyncImage(
                    model = avatarUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                    loading = {},
                    error = {},
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
