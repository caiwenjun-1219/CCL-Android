package com.zhayi.qookix.campfire

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/**
 * 内置的 Campfire Android 版（官方 APK，随安装包一起分发）。
 *
 * 为什么不是「把联机协议抄进 CCL」：Campfire 官方 Android 版与桌面版用**同一套联机协议**，
 * 手机与电脑能进同一个房间；它的邀请码、大厅、节点测速、EasyTier 组件都由上游维护。
 * 内置官方签名 APK 比自行移植更可靠，也能随上游更新。
 *
 * 为什么必须单独安装、不能直接启动：Android 不允许一个应用运行另一个应用的代码 ——
 * Campfire 需要自己的前台服务、VPN（TUN）与 EasyTier 组件，只能作为独立应用安装。
 * CCL 负责「带进来 + 一键装 + 一键开」，装完后房间能力完全由 Campfire 提供。
 */
object CampfireBundled {

    /** Campfire Android 的包名（取自官方 APK）。 */
    const val PACKAGE = "top.mccampfire.app"

    private const val ASSET_NAME = "Campfire.apk"
    private const val DIR_NAME = "campfire"

    /** 本安装包里内置的 APK 版本名（仅用于界面展示；实际以解析结果为准）。 */
    const val BUNDLED_VERSION = "0.1.0"

    /** 设备上已安装的 Campfire 版本名；未安装返回 null。 */
    fun installedVersionName(context: Context): String? = try {
        context.packageManager.getPackageInfo(PACKAGE, 0).versionName
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }

    fun isInstalled(context: Context): Boolean = installedVersionName(context) != null

    /**
     * 已安装就直接打开；返回 false 表示没装（调用方应走安装流程）。
     */
    fun openIfInstalled(context: Context): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(PACKAGE) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (e: Throwable) {
            false
        }
    }

    /**
     * 把 assets 里的 APK 解出来（可放后台线程），返回后交给 [installPrepared]。
     *
     * 解压目标放在 `files/campfire/`（不是 cache）—— 系统安装器读取时应用可能被切到后台，
     * cache 有被清理的风险；用 files 目录再用 FileProvider 授权一次性读权限。
     */
    fun prepare(context: Context): File? = extract(context)

    /**
     * 把已解压的 APK 交给系统安装器。**必须在主线程调用**（会启动 Activity）。
     *
     * @return 失败原因（用户可读），成功返回 null。
     */
    fun installPrepared(context: Context, apk: File): String? {
        val uri: Uri = try {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        } catch (e: Throwable) {
            return "无法生成安装包地址：${e.message ?: e.javaClass.simpleName}"
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return try {
            context.startActivity(intent)
            null
        } catch (e: Throwable) {
            // 部分 ROM 没有安装器（或企业设备禁用侧载）时给明确出口
            "无法唤起系统安装器：${e.message ?: e.javaClass.simpleName}"
        }
    }

    /** 内置 APK 的文件大小（字节），用于界面提示。 */
    fun bundledSizeBytes(context: Context): Long {
        val size = try {
            context.assets.open(ASSET_NAME).use { it.available().toLong() }
        } catch (e: Throwable) {
            0L
        }
        // available() 对压缩资产在个别 ROM 上会返回 0，回退到官方包体积
        return if (size > 0) size else 35_000_000L
    }

    /** 解压到 files/campfire/Campfire.apk，命中缓存则不重复拷贝 35MB。 */
    private fun extract(context: Context): File? {
        return try {
            val dir = File(context.filesDir, DIR_NAME).apply { mkdirs() }
            val out = File(dir, "Campfire.apk")
            val assetSize = try {
                context.assets.open(ASSET_NAME).use { it.available().toLong() }
            } catch (e: Throwable) {
                0L
            }
            if (out.exists() && out.length() > 0 && (assetSize <= 0 || out.length() == assetSize)) {
                return out
            }
            context.assets.open(ASSET_NAME).use { input ->
                out.outputStream().use { input.copyTo(it) }
            }
            if (out.length() > 0) out else null
        } catch (e: Throwable) {
            null
        }
    }
}
