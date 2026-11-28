package com.zhayi.qookix.compose.pages

import android.content.Context
import com.zhayi.qookix.compose.bridge.optText
import org.json.JSONArray

/**
 * 云控公告条目（由 `fetch_announcements` 返回，服务端已筛过时间窗/上下架）。
 *
 * 字段与 CCL 账号服务 `announcementView` 一一对应，故意不在这里做文案转换 ——
 * level 只管配色，展示文案交给 UI 按当前语言决定。
 */
data class AnnouncementUi(
    val id: String,
    val title: String,
    val body: String,
    /** `info` / `warn` / `critical`，Rust 侧已收敛，其他值不可能出现。 */
    val level: String,
    /** 「查看详情」的外链；纯文本公告为空串。 */
    val url: String,
)

/**
 * 解析 Rust `fetch_announcements` 的返回。
 *
 * 与服务端一样按「有标题才算一条」过滤：空标题渲染出来是个空盒子。
 * id 是列表 key，必须唯一非空 —— 缺失时用标题兜底，避免 LazyColumn 撞 key。
 */
fun parseAnnouncements(json: String): List<AnnouncementUi> {
    return try {
        val arr = JSONArray(json)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val title = o.optText("title")?.trim().orEmpty()
            if (title.isEmpty()) return@mapNotNull null
            val id = o.optText("id")?.trim().orEmpty().ifBlank { title }
            AnnouncementUi(
                id = id,
                title = title,
                body = o.optText("body").orEmpty().trim(),
                level = o.optText("level")?.trim().orEmpty().ifBlank { "info" },
                url = normalizeUrl(o.optText("url").orEmpty()),
            )
        }.distinctBy { it.id }
    } catch (_: Exception) {
        emptyList()
    }
}

/**
 * 云控里填的外链常常不带协议（例如 `ccl.caiwenjun.top`）。
 * `Uri.parse` 会把这种字符串当成没有 scheme 的地址，Intent 直接抛
 * ActivityNotFoundException —— 用户看到的就是「点了没反应 / 打不开链接」。
 */
private fun normalizeUrl(raw: String): String {
    val url = raw.trim()
    if (url.isEmpty()) return ""
    return if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(url)) url else "https://$url"
}

/**
 * 本次进程是否已经弹过启动公告。
 *
 * 首页会随导航重建（remember 失效），但弹窗只该在「打开 App 后第一次进首页」
 * 出现一次；用进程级标记而不是本地存储，下次启动仍能提醒新公告。
 */
internal object AnnouncementPopup {
    var shownThisSession: Boolean = false
}

/**
 * 公告的进程级缓存 + 本地「已关闭」记录。
 *
 * 缓存理由同 [NewsCache]：切页会重建 HomeRoute，没缓存的话公告每次都要等一次
 * 网络往返才出现。TTL 比新闻短（5 分钟）—— 公告是运营动作，用户可能刚发完
 * 就想在手机上确认。
 */
internal object AnnouncementCache {

    var items: List<AnnouncementUi> = emptyList()
        private set

    private var fetchedAt: Long = 0L

    fun shouldRefresh(now: Long = System.currentTimeMillis()): Boolean =
        items.isEmpty() || now - fetchedAt > TTL_MS

    fun update(list: List<AnnouncementUi>, now: Long = System.currentTimeMillis()) {
        items = list
        fetchedAt = now
    }

    /**
     * 用户点过「关闭」的公告 id。
     *
     * 存本地而不是只放内存：公告通常挂几天，每次重开 App 又弹一遍会很烦。
     * 只记 id，不记内容 —— 云控改了正文，同一条不会再提醒（这是有意的，
     * 重要更新应该发新公告）。
     */
    fun dismissedIds(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_DISMISSED, emptySet())?.toSet().orEmpty()

    fun dismiss(context: Context, id: String) {
        if (id.isBlank()) return
        val set = dismissedIds(context).toMutableSet()
        if (!set.add(id)) return
        // 上限 50：只保留最近关闭的，避免 SharedPreferences 无限长
        val trimmed = if (set.size > MAX_DISMISSED) set.toList().takeLast(MAX_DISMISSED).toSet() else set
        prefs(context).edit().putStringSet(KEY_DISMISSED, trimmed).apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private const val PREFS = "qookix_notice"
    private const val KEY_DISMISSED = "dismissed_announcements"
    private const val MAX_DISMISSED = 50

    /** 5 分钟。 */
    private const val TTL_MS = 5 * 60_000L
}
