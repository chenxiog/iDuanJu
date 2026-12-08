package app.iduanju.ui.tv.sources

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import app.iduanju.IdjApp
import app.iduanju.core.hls.HLSAdFilter
import app.iduanju.ui.player.DanmakuPrefs
import app.iduanju.ui.player.PlayerPrefs
import app.iduanju.ui.player.speedText
import app.iduanju.ui.theme.IdjThemeColors
import app.iduanju.ui.tv.components.LocalTvOverlayHost
import app.iduanju.ui.tv.components.TvGroupHeader
import app.iduanju.ui.tv.components.TvIcon
import app.iduanju.ui.tv.components.TvIconView
import app.iduanju.ui.tv.components.TvListGroup
import app.iduanju.ui.tv.components.TvListRow
import app.iduanju.ui.tv.components.TvMenuOption
import app.iduanju.ui.tv.components.TvOverlayHost
import app.iduanju.ui.tv.components.TvTextEntrySpec
import app.iduanju.ui.tv.components.TvToggleSwitch
import app.iduanju.ui.tv.components.openTextEntry
import app.iduanju.ui.tv.focus.LocalTvToast
import app.iduanju.ui.tv.focus.TvToast
import app.iduanju.ui.tv.theme.TvDimens
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

private val SPEED_OPTIONS = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
private val OPACITY_STEPS = (4..20).map { it / 20f }
private val FONT_STEPS = (13..28).map { it / 20f }
private const val ADULT_TITLE = "显示成人片源？"
private const val ADULT_MESSAGE = "仅限年满 18 周岁的用户。开启后你自行安装的成人片源、频道与漫画插件才会显示；可随时在这里关闭。"
private const val ADULT_CONFIRM = "我已年满 18 周岁"

/** 片源管理里与触屏端对齐的功能开关、播放和弹幕偏好。 */
@Composable
fun TvSourceSettings() {
    val app = IdjApp.instance
    val host = LocalTvOverlayHost.current
    val toast = LocalTvToast.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var residue by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { residue = app.tvbox.jarSandboxBytes() }
    Column(verticalArrangement = Arrangement.spacedBy(TvDimens.spaceXl)) {
        FeatureSection(residue, host, toast, scope) { scope.launch { residue = app.tvbox.jarSandboxBytes() } }
        AdultSection(host, toast)
        PlaybackSection(ctx, host, toast)
        DanmakuSection(ctx, toast)
    }
}

@Composable
private fun FeatureSection(residue: Long, host: TvOverlayHost, toast: TvToast, scope: CoroutineScope, reloadResidue: () -> Unit) {
    val settings = IdjApp.instance.settings
    Column {
        TvGroupHeader("首页与片源")
        TvListGroup {
            SwitchRow("sources:channels", "频道", "同步触屏首页「频道」标签。电视端不提供频道工作台。", TvIcon.Filter, settings.showChannelsTab) {
                settings.updateShowChannelsTab(!settings.showChannelsTab)
            }
            SwitchRow("sources:manga", "漫画", "只同步触屏首页「漫画」标签。", TvIcon.File, settings.showMangaTab) {
                settings.updateShowMangaTab(!settings.showMangaTab)
            }
            SwitchRow("sources:novel", "底部小说入口", "只同步触屏底部栏的小说入口。", TvIcon.File, settings.showNovelTab) {
                settings.updateShowNovelTab(!settings.showNovelTab)
            }
            SwitchRow("sources:music", "底部音乐入口", "只同步触屏底部栏的音乐入口。", TvIcon.Play, settings.showMusicTab) {
                settings.updateShowMusicTab(!settings.showMusicTab)
            }
            SwitchRow("sources:tvbox", "显示 TVBox", "开启后电视侧栏出现 TVBox。", TvIcon.Movie, settings.showTVBoxTab) {
                val next = !settings.showTVBoxTab
                settings.updateShowTVBoxTab(next)
                if (!next) IdjApp.instance.tvbox.unloadJars()
            }
            if (residue > 0L) ResidueRow(residue, host, toast, scope, reloadResidue)
            SwitchRow("sources:cms", "启用苹果 CMS 采集站", "开启后首页、搜索和找剧显示采集站。", TvIcon.Dns, settings.enableCMS) {
                settings.updateEnableCMS(!settings.enableCMS)
            }
            if (settings.enableCMS) {
                TvListRow("sources:cms:add", "添加采集站", { askCms(host, scope, toast) }, icon = TvIcon.Link, subtitle = "仅支持 https 域名。http / IP 请到 TVBox 手动加站")
            }
        }
    }
}

@Composable
private fun ResidueRow(residue: Long, host: TvOverlayHost, toast: TvToast, scope: CoroutineScope, reload: () -> Unit) {
    val mb = String.format(Locale.US, "%.1f MB", residue / (1024.0 * 1024.0))
    TvListRow("sources:tvbox:purge", "清理 TVBox 历史残留（$mb）", {
        host.confirm("清理 TVBox 历史残留？", "清扫旧版 JAR 写入的 .so、隔离笼与 Android/data 垃圾。", "清理") {
            scope.launch {
                val report = IdjApp.instance.tvbox.purgeJarSandboxAndResidue()
                reload()
                val freed = String.format(Locale.US, "%.1f", report.freedBytes / (1024.0 * 1024.0))
                toast.show(if (report.deletedFiles > 0) "已清理 ${report.deletedFiles} 个残留文件（释放 $freed MB）" else "已清理干净")
            }
        }
    }, icon = TvIcon.Delete, subtitle = "一键清扫旧版 TVBox JAR 残留")
}

private fun askCms(host: TvOverlayHost, scope: CoroutineScope, toast: TvToast) {
    openTextEntry(host, TvTextEntrySpec("采集站名称", placeholder = "名称") { name ->
        openTextEntry(host, TvTextEntrySpec("采集接口", placeholder = "https://…/api.php/provide/vod/", snippets = listOf("https://")) { api ->
            scope.launch {
                val message = withContext(Dispatchers.IO) {
                    runCatching { IdjApp.instance.cms.add(name, api, false) }
                }.fold(
                    { "已添加采集站 ${it.name}" },
                    {
                        val err = it.message ?: "添加失败"
                        if (err.contains("https") || err.contains("IP")) "$err。http / IP 请到 TVBox 手动加站" else err
                    },
                )
                toast.show(message)
            }
        })
    })
}

@Composable
private fun AdultSection(host: TvOverlayHost, toast: TvToast) {
    val cms = IdjApp.instance.cms
    Column {
        TvGroupHeader("成人内容（默认隐藏）")
        TvListGroup {
            SwitchRow("sources:adult", "显示成人片源", "成人插件 / 采集站 / 频道 / 漫画 · 仅限年满 18 周岁", TvIcon.Movie, cms.adultUnlocked) {
                if (cms.adultUnlocked) {
                    cms.adultUnlocked = false
                    toast.show("已隐藏成人片源")
                } else {
                    host.confirm(ADULT_TITLE, ADULT_MESSAGE, ADULT_CONFIRM) {
                        cms.adultUnlocked = true
                        toast.show("已显示成人片源")
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaybackSection(ctx: android.content.Context, host: TvOverlayHost, toast: TvToast) {
    val app = IdjApp.instance
    var speed by remember { mutableStateOf(nearestSpeed(PlayerPrefs.getSpeed(ctx))) }
    var autoNext by remember { mutableStateOf(PlayerPrefs.getAutoNext(ctx)) }
    var autoDrama by remember { mutableStateOf(PlayerPrefs.getAutoContinueNextDrama(ctx)) }
    var adStrip by remember { mutableStateOf(HLSAdFilter.enabled) }
    var prefetch by remember { mutableStateOf(app.settings.prefetchEnabled) }
    var cache by remember { mutableStateOf(app.settings.playbackCacheMB) }
    Column {
        TvGroupHeader("播放设置")
        TvListGroup {
            TvListRow("sources:speed", "默认倍速", { openSpeed(host, ctx, speed) { speed = it } }, icon = TvIcon.Speed, trailing = { ValueTrailing(speedText(speed)) })
            SwitchRow("sources:autonext", "自动连播下一集", "当前剧集播完后自动切至下一集", TvIcon.SkipNext, autoNext) {
                autoNext = !autoNext
                PlayerPrefs.setAutoNext(ctx, autoNext)
                toast.show(if (autoNext) "已开启自动连播" else "已关闭自动连播")
            }
            SwitchRow("sources:autonext-drama", "播完连刷推荐", "追完最后一集后自动衔接推荐短剧", TvIcon.Movie, autoDrama) {
                autoDrama = !autoDrama
                PlayerPrefs.setAutoContinueNextDrama(ctx, autoDrama)
            }
            SwitchRow("sources:adstrip", "去广告", "去掉 HLS 片源里插播的广告片段", TvIcon.Filter, adStrip) {
                adStrip = !adStrip
                HLSAdFilter.enabled = adStrip
                app.settings.adStripEnabled = adStrip
            }
            SwitchRow("sources:prefetch", "预加载下一集", "播放时提前缓存下一集", TvIcon.CloudDownload, prefetch) {
                prefetch = !prefetch
                app.settings.prefetchEnabled = prefetch
            }
            TvListRow("sources:cache", "播放缓存上限", { openCache(host, cache) { cache = it; app.settings.playbackCacheMB = it } }, icon = TvIcon.Folder, trailing = { ValueTrailing("$cache MB") })
        }
    }
}

@Composable
private fun DanmakuSection(ctx: android.content.Context, toast: TvToast) {
    val host = LocalTvOverlayHost.current
    var on by remember { mutableStateOf(PlayerPrefs.getDanmaku(ctx)) }
    Column {
        TvGroupHeader("全局弹幕偏好")
        TvListGroup {
            SwitchRow("sources:danmaku", "默认开启弹幕", "进入播放器时默认展示弹幕流", TvIcon.Play, on) {
                on = !on
                PlayerPrefs.setDanmaku(ctx, on)
                toast.show(if (on) "已默认开启弹幕" else "已默认关闭弹幕")
            }
            MenuRow("sources:danmaku:area", "弹幕显示区域", DanmakuPrefs.AREA_STEPS[DanmakuPrefs.areaLevel]) {
                host.menu("弹幕显示区域", null, DanmakuPrefs.AREA_STEPS.mapIndexed { index, label ->
                    TvMenuOption("danmaku-area:$index", label, isSelected = index == DanmakuPrefs.areaLevel) { DanmakuPrefs.areaLevel = index }
                })
            }
            MenuRow("sources:danmaku:speed", "弹幕滚动速度", DanmakuPrefs.SPEED_LABELS[DanmakuPrefs.speedLevel]) {
                host.menu("弹幕滚动速度", null, DanmakuPrefs.SPEED_LABELS.mapIndexed { index, label ->
                    TvMenuOption("danmaku-speed:$index", label, isSelected = index == DanmakuPrefs.speedLevel) { DanmakuPrefs.speedLevel = index }
                })
            }
            MenuRow("sources:danmaku:opacity", "弹幕不透明度", "${(DanmakuPrefs.opacity * 100f).roundToInt()}%") {
                host.menu("弹幕不透明度", null, OPACITY_STEPS.map { step ->
                    val label = "${(step * 100f).roundToInt()}%"
                    TvMenuOption("danmaku-opacity:$label", label, isSelected = kotlin.math.abs(step - DanmakuPrefs.opacity) < 0.01f) { DanmakuPrefs.opacity = step }
                })
            }
            MenuRow("sources:danmaku:font", "弹幕字号缩放", "${DanmakuPrefs.fontSp.roundToInt()} sp") {
                host.menu("弹幕字号缩放", null, FONT_STEPS.map { step ->
                    val label = "${(DanmakuPrefs.BASE_FONT_SP * step).roundToInt()} sp"
                    TvMenuOption("danmaku-font:$label", label, isSelected = kotlin.math.abs(step - DanmakuPrefs.fontScale) < 0.01f) { DanmakuPrefs.fontScale = step }
                })
            }
            SwitchRow("sources:danmaku:avoid", "防挡字幕", "自动避开画面底部字幕显示区", TvIcon.Filter, DanmakuPrefs.avoidSubtitle) {
                DanmakuPrefs.avoidSubtitle = !DanmakuPrefs.avoidSubtitle
            }
        }
    }
}

@Composable
private fun SwitchRow(key: String, title: String, subtitle: String, icon: TvIcon, on: Boolean, onToggle: () -> Unit) {
    TvListRow(key, title, onToggle, icon = icon, subtitle = subtitle, trailing = { TvToggleSwitch(on) })
}

@Composable
private fun MenuRow(key: String, title: String, value: String, onClick: () -> Unit) {
    TvListRow(key, title, onClick, trailing = { ValueTrailing(value) })
}

@Composable
private fun ValueTrailing(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(TvDimens.spaceMd), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = IdjThemeColors.secondary, fontSize = TvDimens.textMeta)
        TvIconView(TvIcon.ChevronRight, tint = IdjThemeColors.secondary)
    }
}

private fun openSpeed(host: TvOverlayHost, ctx: android.content.Context, current: Float, onPick: (Float) -> Unit) {
    host.menu("默认倍速", "选 1.0× 即恢复原速", SPEED_OPTIONS.map { speed ->
        TvMenuOption("speed:$speed", speedText(speed), isSelected = speed == current) {
            onPick(speed)
            PlayerPrefs.setSpeed(ctx, speed)
        }
    })
}

private fun openCache(host: TvOverlayHost, current: Int, onPick: (Int) -> Unit) {
    val steps = (100..2000 step 100).toList()
    host.menu("播放缓存上限", null, steps.map { mb ->
        TvMenuOption("cache:$mb", "$mb MB", isSelected = mb == current) { onPick(mb) }
    })
}

private fun nearestSpeed(saved: Float): Float = SPEED_OPTIONS.minBy { kotlin.math.abs(it - saved) }
