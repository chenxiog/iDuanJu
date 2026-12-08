package app.iduanju.ui.tv.tvbox

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontWeight
import app.iduanju.IdjApp
import app.iduanju.core.tvbox.Trust
import app.iduanju.ui.theme.IdjThemeColors
import app.iduanju.ui.tv.TvRoutes
import app.iduanju.ui.tv.components.LocalTvOverlayHost
import app.iduanju.ui.tv.components.TvListGroup
import app.iduanju.ui.tv.components.TvListRow
import app.iduanju.ui.tv.components.TvMenuOption
import app.iduanju.ui.tv.components.TvTextEntrySpec
import app.iduanju.ui.tv.components.TvToggleSwitch
import app.iduanju.ui.tv.components.openTextEntry
import app.iduanju.ui.tv.focus.LocalTvToast
import app.iduanju.ui.tv.focus.TvPage
import app.iduanju.ui.tv.focus.TvPageShell
import app.iduanju.ui.tv.theme.TvDimens
import app.iduanju.tvbox.ImportResult
import app.iduanju.tvbox.TVBoxStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** 电视端 TVBox 配置。调用与触屏配置页相同的 store 方法，不用文件选择器。 */
@Composable
fun TvTvBoxConfigScreen() {
    val store = IdjApp.instance.tvbox
    val settings = IdjApp.instance.settings
    val toast = LocalTvToast.current
    val scope = rememberCoroutineScope()
    val adult = IdjApp.instance.cms.adultUnlocked
    val repo = store.activeRepo
    var sandboxBytes by remember { mutableStateOf(0L) }
    LaunchedEffect(store.repos.size, settings.allowTVBoxJar) { sandboxBytes = store.jarSandboxBytes() }
    fun runImport(label: String, block: suspend () -> ImportResult) {
        scope.launch {
            toast.show(label)
            val message = try {
                when (val result = block()) {
                    is ImportResult.Imported -> "已导入「${result.repo.name}」：${result.repo.sites.size} 个站点，${result.repo.lives.size} 个直播"
                    is ImportResult.Depot -> "已添加多仓「${result.depot.name}」"
                    is ImportResult.Attachment -> "已保存附件「${result.name}」"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e.message ?: "导入失败"
            }
            toast.show(message)
        }
    }
    TvPage(routeKey = TvRoutes.TVBOX_CONFIG, initialFocus = { "tvboxcfg:url" }) {
        TvPageShell {
            Column(verticalArrangement = Arrangement.spacedBy(TvDimens.spaceLg)) {
                Text("TVBox 配置", color = IdjThemeColors.text, fontSize = TvDimens.textDisplay, fontWeight = FontWeight.ExtraBold)
                Text("导入只下载配置本身。http 和 IP 可以在这里手动加站。", color = IdjThemeColors.secondary, fontSize = TvDimens.textMeta)
                ImportGroup(store, adult, ::runImport)
                if (store.state.depots.isNotEmpty()) DepotGroup(store, ::runImport)
                RepoGroup(store)
                repo?.let { current ->
                    CurrentGroup(store, current, adult)
                    SiteGroup(store, current)
                    LiveGroup(store, current)
                    ParseGroup(store, current)
                }
                NetworkGroup(store)
                JarGroup(store, settings, sandboxBytes) { scope.launch { sandboxBytes = store.jarSandboxBytes() } }
            }
        }
    }
}

@Composable
private fun ImportGroup(store: TVBoxStore, adult: Boolean, runImport: (String, suspend () -> ImportResult) -> Unit) {
    val host = LocalTvOverlayHost.current
    TvListGroup {
        TvListRow("tvboxcfg:url", "从网址导入", {
            openTextEntry(host, TvTextEntrySpec("配置网址", placeholder = "https://…/tvbox.json") { text ->
                val target = text.trim()
                if (target.isNotEmpty()) runImport("正在获取配置…") { store.importUrl(target) }
            })
        }, subtitle = "明文、加密配置或多仓地址")
        TvListRow("tvboxcfg:paste", "粘贴导入", {
            openTextEntry(host, TvTextEntrySpec("粘贴配置", placeholder = "JSON、M3U、TXT 或地址") { text ->
                if (text.isNotBlank()) runImport("正在解析…") { store.importText(text) }
            })
        })
        TvListRow("tvboxcfg:manual", "手动添加苹果 CMS", {
            openTextEntry(host, TvTextEntrySpec("站点名称", placeholder = "可留空") { name ->
                openTextEntry(host, TvTextEntrySpec("采集接口", placeholder = "http(s)://…/api.php/provide/vod/") { api ->
                    if (api.isBlank()) return@TvTextEntrySpec
                    if (!adult) {
                        runImport("正在保存…") { store.addManualSite(name, api, false) }
                    } else {
                        host.menu("这个站点的类型", "成人站只在解锁 18+ 后显示", listOf(
                            TvMenuOption("tvboxcfg:manual:normal", "普通站") { runImport("正在保存…") { store.addManualSite(name, api, false) } },
                            TvMenuOption("tvboxcfg:manual:adult", "成人站") { runImport("正在保存…") { store.addManualSite(name, api, true) } },
                        ))
                    }
                })
            })
        }, subtitle = "支持 http、https 和 IP，归入自建配置")
    }
}

@Composable
private fun DepotGroup(store: TVBoxStore, runImport: (String, suspend () -> ImportResult) -> Unit) {
    val host = LocalTvOverlayHost.current
    Text("多仓", color = IdjThemeColors.secondary, fontSize = TvDimens.textMeta)
    TvListGroup {
        store.state.depots.forEach { depot ->
            TvListRow("tvboxcfg:depot:${depot.id}", depot.name, {
                host.menu(depot.name, null, listOf(
                    TvMenuOption("tvboxcfg:depot:update:${depot.id}", "更新多仓") { runImport("正在更新多仓…") { store.importUrl(depot.url, name = depot.name) } },
                ) + depot.entries.map { entry ->
                    TvMenuOption("tvboxcfg:depot:open:${depot.id}:${entry.url}", entry.name, detail = entry.url) {
                        runImport("正在获取「${entry.name}」…") { store.openDepot(depot, entry, false) }
                    }
                } + if (store.repos.none { it.record.depot == depot.id }) listOf(
                    TvMenuOption("tvboxcfg:depot:remove:${depot.id}", "移除多仓") { store.removeDepot(depot.id) },
                ) else emptyList())
            }, subtitle = "${depot.entries.size} 个配置")
        }
    }
}

@Composable
private fun RepoGroup(store: TVBoxStore) {
    val host = LocalTvOverlayHost.current
    val toast = LocalTvToast.current
    val scope = rememberCoroutineScope()
    Text("已导入的配置", color = IdjThemeColors.secondary, fontSize = TvDimens.textMeta)
    if (store.repos.isEmpty()) {
        Text("还没有配置。支持明文、Base64 / AES 加密、多仓、HTTP 与 IP 地址。", color = IdjThemeColors.secondary, fontSize = TvDimens.textMeta)
        return
    }
    TvListGroup {
        store.repos.forEach { item ->
            val selected = item.id == store.activeRepo?.id
            TvListRow("tvboxcfg:repo:${item.id}", item.name, {
                host.menu(item.name, item.error, buildList {
                    add(TvMenuOption("tvboxcfg:repo:use:${item.id}", "使用这个配置", isSelected = selected) { store.select(item.id) })
                    if (item.record.url.isNotEmpty()) add(TvMenuOption("tvboxcfg:repo:refresh:${item.id}", "刷新") {
                        host.confirm("刷新「${item.name}」？", "会重新获取配置，站点缓存一并更新。", "刷新") {
                            scope.launch {
                                toast.show("正在刷新…")
                                val message = try {
                                    store.refresh(item.id)
                                    "已刷新「${item.name}」"
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    e.message ?: "刷新失败"
                                }
                                toast.show(message)
                            }
                        }
                    })
                    add(TvMenuOption("tvboxcfg:repo:rename:${item.id}", "重命名") {
                        openTextEntry(host, TvTextEntrySpec("重命名", value = item.name) { store.rename(item.id, it) })
                    })
                    if (item.config.hasCode) add(TvMenuOption("tvboxcfg:repo:trust:${item.id}", if (item.trusted) "取消信任" else "信任") {
                        if (item.trusted) store.setTrust(item.id, Trust.Denied)
                        else host.confirm("信任「${item.name}」？", "信任后，其中的 JS、Python 与 JAR 站点才会运行。", "信任") { store.setTrust(item.id, Trust.Trusted) }
                    })
                    add(TvMenuOption("tvboxcfg:repo:delete:${item.id}", "删除") {
                        host.confirm("删除「${item.name}」？", "站点、直播源和它们的缓存会一起移除，观看记录保留。", "删除") { store.remove(item.id) }
                    })
                })
            }, subtitle = item.error ?: "${item.sites.size} 站点 · ${item.lives.size} 直播", trailing = if (selected) ({ Text("当前", color = IdjThemeColors.accent, fontSize = TvDimens.textMeta) }) else null)
        }
    }
}

@Composable
private fun CurrentGroup(store: TVBoxStore, repo: app.iduanju.tvbox.TVBoxRepo, adult: Boolean) {
    val host = LocalTvOverlayHost.current
    val scope = rememberCoroutineScope()
    val toast = LocalTvToast.current
    Text("当前配置", color = IdjThemeColors.secondary, fontSize = TvDimens.textMeta)
    TvListGroup {
        if (repo.record.url.isNotEmpty()) TvListRow("tvboxcfg:refresh", "刷新当前配置", {
            scope.launch {
                toast.show("正在刷新…")
                val message = try {
                    store.refresh(repo.id)
                    "已刷新「${repo.name}」"
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    e.message ?: "刷新失败"
                }
                toast.show(message)
            }
        }, subtitle = repo.record.url)
        if (repo.config.hasCode) {
            val trusted = repo.trusted
            TvListRow("tvboxcfg:trust", if (trusted) "已信任，取消信任" else "信任这个配置", {
                if (trusted) store.setTrust(repo.id, Trust.Denied)
                else host.confirm("信任这个配置？", "信任后，其中的 JS、Python 与 JAR 站点才会运行。配置更新后会重新询问。", "信任") {
                    store.setTrust(repo.id, Trust.Trusted)
                }
            }, trailing = { TvToggleSwitch(trusted) })
        }
        val probing = store.visibleSites(repo, adult).filter { !it.site.kind.isCode || repo.trusted }
        TvListRow("tvboxcfg:speed", if (store.testing) "停止测速" else "测速", {
            if (store.testing) store.stopSpeedTest() else store.testSpeed(probing.map { it.uid })
        }, subtitle = "只测当前可见、且已允许运行的站点")
        TvListRow("tvboxcfg:sites:on", "站点与直播全部开启", { store.setAllEnabled(repo.id, repo.sites.map { it.uid } + repo.lives.map { it.uid }, true) })
        TvListRow("tvboxcfg:sites:off", "站点与直播全部关闭", { store.setAllEnabled(repo.id, repo.sites.map { it.uid } + repo.lives.map { it.uid }, false) })
    }
}

@Composable
private fun SiteGroup(store: TVBoxStore, repo: app.iduanju.tvbox.TVBoxRepo) {
    Text("点播站", color = IdjThemeColors.secondary, fontSize = TvDimens.textMeta)
    TvListGroup {
        repo.sites.forEach { site ->
            val on = repo.enabled(site.uid)
            val ms = store.latency[site.uid]
            val speed = when {
                ms == null -> null
                ms < 0 -> "测速失败"
                else -> "$ms ms"
            }
            TvListRow(
                "tvboxcfg:site:${site.uid}", site.site.name,
                { store.setEnabled(repo.id, site.uid, !on) },
                subtitle = listOfNotNull(site.site.kind.badge, speed, if (site.site.adult) "成人" else null).joinToString(" · "),
                trailing = { TvToggleSwitch(on) },
            )
        }
    }
}

@Composable
private fun LiveGroup(store: TVBoxStore, repo: app.iduanju.tvbox.TVBoxRepo) {
    if (repo.lives.isEmpty()) return
    Text("直播源", color = IdjThemeColors.secondary, fontSize = TvDimens.textMeta)
    TvListGroup {
        repo.lives.forEach { live ->
            val on = repo.enabled(live.uid)
            TvListRow(
                "tvboxcfg:live:${live.uid}", live.live.name,
                { store.setEnabled(repo.id, live.uid, !on) },
                subtitle = live.live.url.ifEmpty { live.live.api.ifEmpty { "配置内置" } },
                trailing = { TvToggleSwitch(on) },
            )
        }
    }
}

@Composable
private fun ParseGroup(store: TVBoxStore, repo: app.iduanju.tvbox.TVBoxRepo) {
    val host = LocalTvOverlayHost.current
    val current = repo.record.parse
    TvListGroup {
        TvListRow("tvboxcfg:parse", "默认解析", {
            host.menu("默认解析", null, listOf(TvMenuOption("tvboxcfg:parse:auto", "自动（超级解析）", detail = "JSON 解析与网页嗅探同时进行", isSelected = current.isEmpty()) {
                store.setParse(repo.id, "")
            }) + repo.config.parses.map { parse ->
                TvMenuOption("tvboxcfg:parse:${parse.name}", parse.name, isSelected = current == parse.name) { store.setParse(repo.id, parse.name) }
            })
        }, subtitle = current.ifEmpty { "自动（超级解析）" })
    }
}

@Composable
private fun NetworkGroup(store: TVBoxStore) {
    val host = LocalTvOverlayHost.current
    val lan = store.state.allowLan
    val doh = store.state.doh
    Text("网络", color = IdjThemeColors.secondary, fontSize = TvDimens.textMeta)
    TvListGroup {
        TvListRow("tvboxcfg:lan", "允许访问局域网", { store.setAllowLan(!lan) }, subtitle = "家里的 NAS、局域网播放源需要打开", trailing = { TvToggleSwitch(lan) })
        TvListRow("tvboxcfg:doh", "安全 DNS", {
            host.menu("安全 DNS", null, listOf(TvMenuOption("tvboxcfg:doh:system", "系统默认", isSelected = doh.isEmpty()) { store.setDoh("") }) + store.dohOptions().map { option ->
                TvMenuOption("tvboxcfg:doh:${option.name}", option.name, detail = option.url, isSelected = doh == option.name) { store.setDoh(option.name) }
            })
        }, subtitle = doh.ifEmpty { "系统默认" })
        val bridge = store.state.bridgeOn
        TvListRow("tvboxcfg:bridge", "局域网桥接", { store.setBridge(!bridge) }, subtitle = store.bridgeError ?: store.bridgeAddress?.let { "正在监听 $it" } ?: "给手机扫码配对", trailing = { TvToggleSwitch(bridge) })
        if (bridge) TvListRow("tvboxcfg:bridge:code", "更换配对码", { store.renewBridgeCode() }, subtitle = store.state.bridgeCode)
    }
}

@Composable
private fun JarGroup(store: TVBoxStore, settings: app.iduanju.data.SettingsStore, sandboxBytes: Long, refreshBytes: () -> Unit) {
    val host = LocalTvOverlayHost.current
    val toast = LocalTvToast.current
    val scope = rememberCoroutineScope()
    val allow = settings.allowTVBoxJar
    val block = settings.blockTVBoxJarSo
    Text("JAR", color = IdjThemeColors.secondary, fontSize = TvDimens.textMeta)
    TvListGroup {
        TvListRow("tvboxcfg:jar", "允许运行 TVBox JAR 代码", {
            if (allow) {
                settings.updateAllowTVBoxJar(false)
                store.unloadJars()
            } else host.confirm(
                "允许运行 TVBox JAR？",
                "第三方 TVBox JAR 是原生 DEX 代码。本 App 会将其文件读写与偏好设置强制隔离在单独目录内，并默认拦截内含 .so 原生库的 JAR，但仍建议仅使用你信任的源。",
                "仍然开启",
            ) { settings.updateAllowTVBoxJar(true) }
        }, trailing = { TvToggleSwitch(allow) })
        if (allow) TvListRow("tvboxcfg:jar:so", "拦截内置 .so 的 JAR", { settings.updateBlockTVBoxJarSo(!block) }, trailing = { TvToggleSwitch(block) })
        TvListRow("tvboxcfg:jar:purge", "清理 JAR 残留", {
            host.confirm("清理 JAR 沙箱和残留？", "会卸下已加载的 JAR，并删除隔离目录里的残留文件。", "清理") {
                scope.launch {
                    val report = store.purgeJarSandboxAndResidue()
                    refreshBytes()
                    toast.show("已清理 ${report.deletedFiles} 个文件")
                }
            }
        }, subtitle = if (sandboxBytes > 0) "沙箱约 ${sandboxBytes / 1024} KB" else "当前没有可清理的残留")
    }
}
