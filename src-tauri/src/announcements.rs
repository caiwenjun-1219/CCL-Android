//! 云控公告：从 CCL 账号服务拉 `/api/v1/announcements`。
//!
//! ## 为什么需要这个命令
//!
//! 首页「最新新闻」读的是 minecraft.net 的官方新闻（`fetch_news`），跟 CCL
//! 自己的运营消息无关。云控 App 里发的公告（维护通知、版本提醒）桌面端已经
//! 接了 `launcherNews`，安卓端却一直没有数据源 —— 用户在云控发公告，手机
//! 上什么也看不到。
//!
//! 这里只做「拉取 + 字段收敛」：服务端已经把时间窗、上下架过滤好了
//! （`active = 1 AND starts_at <= now AND (ends_at = 0 OR ends_at >= now)`），
//! 客户端不再重复判断，避免两边规则漂移。
//!
//! 协议见 `CCL-Account-Worker/src/update.ts` 的 `announcementView`。

use std::time::Duration;

use serde::Deserialize;
use serde_json::{json, Value};

const ANNOUNCEMENTS_API: &str = "https://zh.ccl.caiwenjun.top/api/v1/announcements";

/// 纯 JSON，正常几十 KB。
const TIMEOUT: Duration = Duration::from_secs(15);

#[derive(Debug, Deserialize)]
struct ApiEnvelope {
    ok: bool,
    data: Option<AnnouncementData>,
    error: Option<ApiError>,
}

#[derive(Debug, Deserialize)]
struct ApiError {
    code: Option<String>,
    message: Option<String>,
}

#[derive(Debug, Deserialize)]
struct AnnouncementData {
    #[serde(default)]
    items: Vec<Announcement>,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
struct Announcement {
    #[serde(default)]
    id: String,
    #[serde(default)]
    title: String,
    #[serde(default)]
    body: String,
    #[serde(default)]
    level: String,
    #[serde(default)]
    url: String,
    #[serde(default)]
    starts_at: i64,
    #[serde(default)]
    ends_at: i64,
}

/// 收敛 level 取值：只认 info / warn / critical，其余一律当 info。
///
/// 旧数据或手改 D1 可能塞进来别的值，前端按字符串配色的地方不能因此崩掉。
fn normalize_level(raw: &str) -> &'static str {
    match raw.trim().to_ascii_lowercase().as_str() {
        "warn" => "warn",
        "critical" => "critical",
        _ => "info",
    }
}

/// 拉取当前生效的公告（最多 10 条，服务端已按时间倒序）。
///
/// 失败返回可读错误串（走 `native_invoke` 的错误通道），由前端静默处理 ——
/// 公告不该拖垮首页。
pub async fn fetch_announcements() -> Result<Vec<Value>, String> {
    let resp = crate::util::http_client()
        .await
        .get(ANNOUNCEMENTS_API)
        .timeout(TIMEOUT)
        .send()
        .await
        .map_err(|e| format!("连不上公告服务：{e}"))?;

    let status = resp.status();
    let envelope: ApiEnvelope = resp
        .json()
        .await
        .map_err(|e| format!("公告服务返回异常（HTTP {}）：{e}", status.as_u16()))?;

    if !envelope.ok {
        let msg = envelope
            .error
            .and_then(|e| e.message.or(e.code))
            .unwrap_or_else(|| format!("HTTP {}", status.as_u16()));
        return Err(format!("公告服务报错：{msg}"));
    }

    let items = envelope.data.map(|d| d.items).unwrap_or_default();
    Ok(items
        .into_iter()
        // 没有标题的条目渲染出来是个空盒子，直接丢。
        .filter(|a| !a.title.trim().is_empty())
        .map(|a| {
            json!({
                "id": a.id,
                "title": a.title.trim(),
                "body": a.body.trim(),
                "level": normalize_level(&a.level),
                "url": a.url.trim(),
                "startsAt": a.starts_at,
                "endsAt": a.ends_at,
            })
        })
        .collect())
}

#[cfg(test)]
mod tests {
    use super::normalize_level;

    #[test]
    fn level_is_normalized() {
        assert_eq!(normalize_level("warn"), "warn");
        assert_eq!(normalize_level("  WARN "), "warn");
        assert_eq!(normalize_level("critical"), "critical");
        assert_eq!(normalize_level("Info"), "info");
        assert_eq!(normalize_level(""), "info");
        assert_eq!(normalize_level("notice"), "info");
    }
}
