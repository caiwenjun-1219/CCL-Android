//! 启动器自更新：查自家更新服务 → 下 APK → 交给系统安装器。
//!
//! 为什么不用 Tauri 官方 updater 插件：那套在桌面端靠 NSIS/AppImage 静默替换，
//! 安卓上没有对应机制，必须走「下载 APK + 系统安装确认」这条路。
//!
//! ## 为什么不再直连 GitHub（2026-11-26）
//!
//! 两条硬伤，都不是调参能救的：
//!
//! 1. **不可达**：国内直连 `api.github.com` 基本超时，而 `ghfast.top` /
//!    `gh-proxy.com` 这类镜像只代 `github.com` 的文件、不代 API（实测 403）。
//!    等于「检查更新」这一步在新版里从来没成功过。
//! 2. **坐标是上游**：`QookiX/QookiX-Launcher-Android` 是 fork 来源，CCL 的包
//!    发在 `caiwenjun-1219/CCL`。照旧逻辑，用户会被提示更新成**别家的包**。
//!
//! 现在统一走账号服务的 `/api/v1/update/check`：服务端按 platform/arch/channel
//! 选版本、给 sha256 与绝对可用的下载地址（GitHub Release 由 Worker 反代），
//! 客户端只认自家域名。协议见 `CCL-Account-Worker/src/update.ts`。
//!
//! 流程与桌面端保持一致的部分：启动静默检查、下载进度事件、可忽略某个版本、
//! 下载完不自动装（由用户点一下再装）。

use std::path::PathBuf;
use std::sync::Mutex;
use std::time::Duration;

use serde::{Deserialize, Serialize};

/// 更新服务的两个坐标。下载地址可能是相对路径（`/dl/gh/...`），按 `UPDATE_HOST` 补全。
const UPDATE_API: &str = "https://zh.ccl.caiwenjun.top/api/v1/update/check";
const UPDATE_HOST: &str = "https://zh.ccl.caiwenjun.top";

/// 下载进度事件名（与桌面端同名，前端逻辑可以照抄）。
pub const PROGRESS_EVENT: &str = "app-update-progress";

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct UpdateInfo {
    pub available: bool,
    pub version: Option<String>,
    pub current_version: String,
    pub notes: Option<String>,
    pub size: Option<u64>,
    /// 这个版本的 APK 已经下好了（路径），前端可以直接给「安装」按钮。
    pub downloaded_path: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct UpdateProgress {
    pub downloaded: u64,
    pub total: u64,
}

/// 待安装的版本信息（check 时记下，download 时用）。
#[derive(Debug, Clone)]
struct PendingRelease {
    version: String,
    url: String,
    size: u64,
    /// 服务端登记的 sha256（小写十六进制）。更新服务一定会给，下载前必须拿到。
    digest: Option<String>,
    /// 远程文件名，用于日志与校验失败提示。
    asset_name: String,
}

/// `/api/v1/update/check` 的响应外壳：`{ ok, data?, error? }`。
#[derive(Debug, Deserialize)]
struct ApiEnvelope {
    ok: bool,
    data: Option<CheckData>,
    error: Option<ApiError>,
}

#[derive(Debug, Deserialize)]
struct ApiError {
    code: Option<String>,
    message: Option<String>,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
struct CheckData {
    latest: Option<ApiRelease>,
    update_available: bool,
    /// 服务端配的全局提示（维护公告之类），当前 UI 还没消费。
    #[allow(dead_code)]
    message: Option<String>,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
struct ApiRelease {
    version: String,
    notes: Option<String>,
    sha256: String,
    size: u64,
    /// 绝对地址，或 `/dl/gh/...` 这种相对路径。
    download_url: String,
}

static PENDING: Mutex<Option<PendingRelease>> = Mutex::new(None);

/// 查版本元数据的超时（纯 JSON，几十 KB）。
const META_TIMEOUT: Duration = Duration::from_secs(20);

/// 把服务端的下载地址绝对化。
fn absolute_download_url(raw: &str) -> String {
    if raw.starts_with("http://") || raw.starts_with("https://") {
        raw.to_string()
    } else if let Some(rest) = raw.strip_prefix('/') {
        format!("{UPDATE_HOST}/{rest}")
    } else {
        format!("{UPDATE_HOST}/{raw}")
    }
}

/// 当前构建的架构名，与服务端 `releases.arch` 对齐（arm64 / x64 / arm）。
fn arch_key() -> &'static str {
    match std::env::consts::ARCH {
        "aarch64" => "arm64",
        "x86_64" => "x64",
        "arm" => "arm",
        _ => "all",
    }
}

use crate::updater_version::UpdateChannel;

/// 下载目录：`<files>/updates`（与 Kotlin 侧 FileProvider 的 updates 路径一致）。
pub fn updates_dir(data_dir: &str) -> PathBuf {
    PathBuf::from(data_dir).join("updates")
}

fn local_apk_path(data_dir: &str, version: &str) -> PathBuf {
    updates_dir(data_dir).join(format!("qookix-{version}.apk"))
}

/// 检查更新。`data_dir` 用来判断这个版本的包是不是已经下过了。
pub async fn check_for_update() -> Result<UpdateInfo, String> {
    let current = env!("CARGO_PKG_VERSION").to_string();
    let data_dir = crate::settings::data_dir_sync().unwrap_or_default();

    let raw_settings = crate::settings::load_raw_settings_sync();
    let channel = UpdateChannel::from_str(
        &crate::settings::raw_str(&raw_settings, &["update_channel", "updateChannel"])
            .unwrap_or_default(),
    );

    // 服务端按 platform/arch/channel 选版本，客户端只负责把当前版本报上去。
    // `current` 是编译期常量（Cargo.toml 的 version）；arch 按实际构建目标报，
    // 模拟器（x86_64）因此不会拿到 arm64 的包。
    let url = format!(
        "{UPDATE_API}?platform=android&arch={}&version={current}&channel={}",
        arch_key(),
        channel.id()
    );
    let resp = crate::util::http_client()
        .await
        .get(&url)
        .timeout(META_TIMEOUT)
        .send()
        .await
        .map_err(|e| format!("连不上更新服务：{e}"))?;

    let status = resp.status();
    let envelope: ApiEnvelope = resp
        .json()
        .await
        .map_err(|e| format!("更新服务返回异常（HTTP {}）：{e}", status.as_u16()))?;

    if !envelope.ok {
        let msg = envelope
            .error
            .and_then(|e| e.message.or(e.code))
            .unwrap_or_else(|| format!("HTTP {}", status.as_u16()));
        return Err(format!("更新服务报错：{msg}"));
    }

    let Some(data) = envelope.data else {
        return Err("更新服务没有返回数据".to_string());
    };

    let no_update = |cur: &str| UpdateInfo {
        available: false,
        version: None,
        current_version: cur.to_string(),
        notes: None,
        size: None,
        downloaded_path: None,
    };

    // 服务端已经做过版本比较，客户端不再自己比一遍 —— 两边的版本规则必须只有一份
    // （老的 `published_after` / `is_newer` 组合就踩过「版本线重置」的坑）。
    if !data.update_available {
        return Ok(no_update(&current));
    }
    let Some(release) = data.latest else {
        return Ok(no_update(&current));
    };

    if release.sha256.trim().is_empty() {
        return Err("更新服务没有提供 sha256，拒绝安装未校验的包".to_string());
    }

    let apk_url = absolute_download_url(&release.download_url);
    let asset_name = apk_url
        .rsplit('/')
        .next()
        .filter(|s| !s.is_empty())
        .unwrap_or("update.apk")
        .to_string();
    let size = release.size;

    let downloaded = local_apk_path(&data_dir, &release.version);
    let downloaded_path = downloaded
        .is_file()
        .then(|| downloaded.to_string_lossy().to_string());

    *crate::util::lock_recover(&PENDING) = Some(PendingRelease {
        version: release.version.clone(),
        url: apk_url,
        size,
        digest: Some(release.sha256.trim().to_ascii_lowercase()),
        asset_name,
    });

    Ok(UpdateInfo {
        available: true,
        version: Some(release.version),
        current_version: current,
        notes: release
            .notes
            .map(|s| s.trim().to_string())
            .filter(|s| !s.is_empty()),
        size: (size > 0).then_some(size),
        downloaded_path,
    })
}

/// 下载更新包，返回落盘的绝对路径。进度走 [`PROGRESS_EVENT`]。
///
/// ## 为什么要传 `version`（2026-10-18 修）
///
/// 原来这个函数只读全局 `PENDING`。`PENDING` 是**单例**，检查 A 版本后
/// 若又检查了 B 版本，它会被覆盖成 B —— 此时前端界面还显示 A，
/// 点「下载」实际下的是 **B**（版本号与文件名都对不上）。
///
/// 现在要求前端把 `check_for_update` 返回的版本号带回来：
///   - 与 `PENDING` 一致 → 正常下载
///   - 不一致 → 报错「版本已变化，请重新检查更新」
/// 这样即使中途又检查了别的版本，也不会下错。
///
/// `version` 传空串时回退到 `PENDING`（保持对旧调用的兼容）。
pub async fn download_update(
    version: Option<String>,
) -> Result<String, String> {

    let pending_all = PENDING
        .lock()
        .unwrap()
        .clone()
        .ok_or_else(|| "请先检查更新".to_string())?;

    // 前端给了版本号就校验一致；没给就用 PENDING 里的
    let pending = match version.as_deref().map(str::trim).filter(|v| !v.is_empty()) {
        Some(v) if v != pending_all.version => {
            return Err(format!(
                "版本已变化（当前待下载 {}，收到 {v}），请重新检查更新",
                pending_all.version
            ))
        }
        _ => pending_all,
    };
    let data_dir = crate::settings::data_dir_sync().unwrap_or_default();
    let dir = updates_dir(&data_dir);
    std::fs::create_dir_all(&dir).map_err(|e| format!("创建更新目录失败：{e}"))?;
    let target = local_apk_path(&data_dir, &pending.version);
    // BE-12：固定 `.part` 名时，连点两次「下载更新」（或静默检查与手动下载重叠）会互相截断 ——
    // 第二个流 `File::create` 直接把第一个清空，两个流再交错写，rename 出来就是撕裂的包。
    // 用时间戳区分，两次各写各的。
    let part = target.with_extension(format!("{}.part", std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).map(|d| d.as_millis()).unwrap_or(0)));

    // ① 期望摘要必须在**下载前**拿到（每下完一个源就立刻校验，对不上换源）。
    // 更新服务在 check 阶段就会给 sha256，拿不到就明确拒绝，不允许「跳过校验直接装」
    // （审计 BE-04 的老问题）。
    let file_name = pending.asset_name.clone();
    let expected = pending.digest.clone().ok_or_else(|| {
        "该版本没有校验值，拒绝安装未校验的更新包".to_string()
    })?;

    // ② 按候选链下载（镜像 → 官方）：每源限时、下完立即校验 sha256，对不上自动换源。
    //    统一走 `util::http_client`（read 30s / 总 1h）—— 这里原来自建 client 带 30s
    //    **总超时**，79MB 的包在稍慢的网络上必然被掐断，等于把更新功能废掉。
    let size = pending.size;
    let progress = |done: u64, total: u64| {
        crate::progress::push_ser(
            PROGRESS_EVENT,
            UpdateProgress {
                downloaded: done,
                total: size.max(total),
            },
        );
    };
    crate::netdl::download_candidates(
        &candidates_for(&pending.url),
        &part,
        size,
        crate::netdl::Expected::Sha256(&expected),
        &progress,
    )
    .await
    .map_err(|e| format!("下载失败：{e}"))?;

    std::fs::rename(&part, &target).map_err(|e| format!("落盘失败：{e}"))?;
    crate::util::log_line(&format!("更新包校验通过：{file_name}"));
    Ok(target.to_string_lossy().to_string())
}

/// 某个下载地址的候选链（镜像 → 官方）。
///
/// 自家更新服务的地址不套镜像链：GitHub 不可达的问题已经在服务端用反代解决，
/// 而 `map()` 会按用户选的镜像根去改写 URL，可能拼出根本不存在的地址。
fn candidates_for(url: &str) -> Vec<String> {
    if url.starts_with(UPDATE_HOST) {
        return vec![url.to_string()];
    }
    crate::mirror::candidate_urls(&crate::mirror::current_base(), url)
}

/// 交给系统安装器（会弹「是否安装」确认，安卓不允许静默装）。
pub fn install_update(path: String) -> Result<(), String> {
    // ⚠️ BE-10：只允许装「更新目录」里的包。
    // 原样把调用方给的路径交给系统安装器，等于 IPC 就能让手机装任意位置的 APK
    // （同文件 download_file:188 有 dest_allowed，这里一直是对称缺口）。
    let data_dir = crate::settings::data_dir_sync().unwrap_or_default();
    let dir = updates_dir(&data_dir);
    let canon_dir = std::fs::canonicalize(&dir).unwrap_or_else(|_| dir.clone());
    let canon = std::fs::canonicalize(&path).map_err(|e| format!("安装包不存在：{e}"))?;
    if !canon.starts_with(&canon_dir) {
        return Err("只能安装更新目录下的安装包".to_string());
    }
    crate::android_bridge::install_apk(&path)
}

#[cfg(test)]
mod tests {
    use super::absolute_download_url;

    #[test]
    fn relative_download_url_is_pinned_to_update_host() {
        // 服务端给的是 `/dl/gh/...` 相对路径（R2 与反代都是这个形态）
        assert_eq!(
            absolute_download_url("/dl/gh/caiwenjun-1219/CCL/releases/download/v2.1.0/x.apk"),
            "https://zh.ccl.caiwenjun.top/dl/gh/caiwenjun-1219/CCL/releases/download/v2.1.0/x.apk"
        );
        // 绝对地址原样保留：将来换 R2 自定义域名或别的 CDN 时不用改客户端
        assert_eq!(
            absolute_download_url("https://example.com/a.apk"),
            "https://example.com/a.apk"
        );
    }
}
