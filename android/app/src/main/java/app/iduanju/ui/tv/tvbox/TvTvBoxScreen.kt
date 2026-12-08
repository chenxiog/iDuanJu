package app.iduanju.ui.tv.tvbox

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.iduanju.IdjApp
import app.iduanju.core.tvbox.SiteKind
import app.iduanju.core.tvbox.Trust
import app.iduanju.core.tvbox.VodFilter
import app.iduanju.core.tvbox.VodItem
import app.iduanju.core.tvbox.LiveKey
import app.iduanju.data.Catalog
import app.iduanju.ui.Routes
import app.iduanju.ui.theme.IdjThemeColors
import app.iduanju.ui.tv.TvRoutes
import app.iduanju.ui.tv.components.LocalTvOverlayHost
import app.iduanju.ui.tv.components.TvButton
import app.iduanju.ui.tv.components.TvChip
import app.iduanju.ui.tv.components.TvEmptyState
import app.iduanju.ui.tv.components.TvListGroup
import app.iduanju.ui.tv.components.TvListRow
import app.iduanju.ui.tv.components.TvMenuOption
import app.iduanju.ui.tv.components.TvPosterCard
import app.iduanju.ui.tv.components.TvTextEntrySpec
import app.iduanju.ui.tv.components.openTextEntry
import app.iduanju.ui.tv.focus.LocalTvCatchAll
import app.iduanju.ui.tv.focus.LocalTvNavigate
import app.iduanju.ui.tv.focus.LocalTvToast
import app.iduanju.ui.tv.focus.TvCatchAll
import app.iduanju.ui.tv.focus.TvPage
import app.iduanju.ui.tv.focus.TvPageBack
import app.iduanju.ui.tv.focus.TvPageShell
import app.iduanju.ui.tv.theme.TvDimens
import app.iduanju.tvbox.LivePane
import app.iduanju.tvbox.SearchPane
import app.iduanju.tvbox.SitePane
import app.iduanju.tvbox.TVBoxHubModel
import app.iduanju.tvbox.TVBoxLiveRef
import app.iduanju.tvbox.TVBoxRepo
import app.iduanju.tvbox.TVBoxSiteRef
import app.iduanju.tvbox.TVBoxStore
import app.iduanju.tvbox.VodListState
import kotlinx.coroutines.launch

private val BOX_SIDE = TvCatchAll("tvbox:side")
private val BOX_MAIN = TvCatchAll("tvbox:main")

/** 电视端 TVBox 点播与直播。左右栏各自成组，方向键在侧栏和内容之间移动。 */
@Composable
fun TvTvBoxScreen(model: TVBoxHubModel = viewModel()) {
    val store = IdjApp.instance.tvbox
    val adult = IdjApp.instance.cms.adultUnlocked
    val repo = store.activeRepo
    val navigate = LocalTvNavigate.current
    val toast = LocalTvToast.current
    LaunchedEffect(repo?.id, repo?.record?.updatedAt, repo?.record?.trust) { model.sync(repo) }
    LaunchedEffect(model.message) { model.message?.let { toast.show(it); model.message = null } }
    val sites = repo?.let { store.visibleSites(it, adult) }.orEmpty()
    val lives = repo?.let { store.visibleLives(it) }.orEmpty()
    val site = sites.firstOrNull { it.uid == store.state.lastSite[repo?.id] }
        ?: sites.firstOrNull { !it.site.kind.isCode || repo?.trusted == true }
        ?: sites.firstOrNull()
    val live = lives.firstOrNull { it.uid == store.state.lastLive[repo?.id] } ?: lives.firstOrNull()
    LaunchedEffect(sites.isEmpty(), lives.isNotEmpty()) {
        if (sites.isEmpty() && lives.isNotEmpty() && model.mode != 1) model.mode = 1
    }
    val siteUid = site?.uid
    TvPage(routeKey = TvRoutes.TVBOX, initialFocus = { if (repo == null) "tvbox:config" else "tvbox:mode:vod" }) {
        TvPageBack {
            val pane = siteUid?.let { model.site(it) }
            when {
                model.mode == 0 && pane != null && pane.folders.isNotEmpty() -> {
                    pane.folders.removeAt(pane.folders.lastIndex)
                    true
                }
                model.mode == 0 && model.search.submitted.isNotEmpty() -> {
                    model.search.clear()
                    true
                }
                else -> false
            }
        }
        TvPageShell {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(TvDimens.spaceLg)) {
                CompositionLocalProvider(LocalTvCatchAll provides BOX_SIDE) {
                    Column(Modifier.width(300.dp), verticalArrangement = Arrangement.spacedBy(TvDimens.spaceMd)) {
                        SideColumn(model, store, repo, sites, site, lives, live) { navigate(TvRoutes.TVBOX_CONFIG) }
                    }
                }
                CompositionLocalProvider(LocalTvCatchAll provides BOX_MAIN) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TvDimens.spaceMd)) {
                        when {
                            repo == null -> TvEmptyState("还没有 TVBox 配置", message = "在左侧打开配置，用网址或文本导入。")
                            repo.needsTrust -> TrustPanel(repo.name) { store.setTrust(repo.id, Trust.Trusted) }
                            model.mode == 1 -> LiveColumn(model, live)
                            else -> VodColumn(model, repo, site, sites)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SideColumn(
    model: TVBoxHubModel,
    store: TVBoxStore,
    repo: TVBoxRepo?,
    sites: List<TVBoxSiteRef>,
    site: TVBoxSiteRef?,
    lives: List<TVBoxLiveRef>,
    live: TVBoxLiveRef?,
    onConfig: () -> Unit,
) {
    Text(repo?.name ?: "TVBox", color = IdjThemeColors.text, fontSize = TvDimens.textTitle, fontWeight = FontWeight.Bold, maxLines = 1)
    Row(horizontalArrangement = Arrangement.spacedBy(TvDimens.spaceSm)) {
        TvChip("tvbox:mode:vod", "点播", onClick = { model.mode = 0 }, isSelected = model.mode == 0)
        TvChip("tvbox:mode:live", "直播", onClick = { model.mode = 1 }, isSelected = model.mode == 1)
    }
    TvListGroup {
        if (model.mode == 0) {
            sites.forEach { item ->
                TvListRow(
                    "tvbox:site:${item.uid}", item.site.name,
                    { repo?.let { store.setLastSite(it.id, item.uid) } },
                    subtitle = item.site.kind.badge,
                    trailing = if (item.uid == site?.uid) ({ Text("当前", color = IdjThemeColors.accent, fontSize = TvDimens.textMeta) }) else null,
                )
            }
            if (sites.isEmpty()) TvListRow("tvbox:empty:vod", "还没有点播站", {}, subtitle = "到配置页打开站点开关")
        } else {
            lives.forEach { item ->
                TvListRow(
                    "tvbox:live:${item.uid}", item.live.name,
                    { repo?.let { store.setLastLive(it.id, item.uid) } },
                    trailing = if (item.uid == live?.uid) ({ Text("当前", color = IdjThemeColors.accent, fontSize = TvDimens.textMeta) }) else null,
                )
            }
            if (lives.isEmpty()) TvListRow("tvbox:empty:live", "还没有直播源", {}, subtitle = "到配置页打开直播开关")
        }
        TvListRow("tvbox:config", "配置", onConfig, subtitle = "导入、信任、开关和手动加站")
    }
}

@Composable
private fun TrustPanel(name: String, onTrust: () -> Unit) {
    val host = LocalTvOverlayHost.current
    TvEmptyState("需要先信任", message = "「$name」含有可执行站点。信任后才会运行其中的 JS、Python 与 JAR。")
    TvButton("tvbox:trust", "信任这个配置", onClick = {
        host.confirm("信任这个配置？", "信任后，其中的 JS、Python 与 JAR 站点才会运行。配置更新后会重新询问。", "信任", onTrust)
    })
}

@Composable
private fun VodColumn(model: TVBoxHubModel, repo: TVBoxRepo, site: TVBoxSiteRef?, sites: List<TVBoxSiteRef>) {
    val host = LocalTvOverlayHost.current
    val navigate = LocalTvNavigate.current
    if (site == null) {
        TvEmptyState("没有可浏览的点播站", message = "到配置页打开站点，或切换到直播。")
        return
    }
    val pane = model.site(site.uid)
    val blocked = site.site.kind.isCode && !repo.trusted
    if (!blocked) LaunchedEffect(site.uid, repo.record.updatedAt, repo.trusted) { pane.ensure() }
    val searchable = sites.filter { it.site.searchable && it.site.kind != SiteKind.Unsupported && (!it.site.kind.isCode || repo.trusted) }
    val search = model.search
    Text(site.site.name, color = IdjThemeColors.text, fontSize = TvDimens.textTitle, fontWeight = FontWeight.Bold, maxLines = 1)
    Row(horizontalArrangement = Arrangement.spacedBy(TvDimens.spaceSm)) {
        TvButton("tvbox:search", if (search.submitted.isEmpty()) "搜索" else "搜索：${search.submitted}", onClick = {
            openTextEntry(host, TvTextEntrySpec("搜索 TVBox", value = search.query, placeholder = "片名或主演") { text ->
                search.query = text
                if (text.isBlank()) search.clear() else search.submit(site.uid, searchable)
            })
        })
        TvChip("tvbox:search:scope", if (search.all) "全部站" else "当前站", onClick = {
            search.all = !search.all
            if (search.query.isNotBlank()) search.submit(site.uid, searchable)
        }, isSelected = search.all)
        if (search.submitted.isNotEmpty()) TvButton("tvbox:search:clear", "清除", onClick = { search.clear() })
    }
    val open: (VodItem) -> Unit = { item ->
        when {
            item.action.isNotEmpty() -> model.action(item)
            item.folder -> { search.clear(); pane.folders.add(item) }
            else -> { Catalog.rememberPreview(item.sid, item.title, item.cover); navigate(Routes.detail(item.sid)) }
        }
    }
    when {
        blocked -> TvEmptyState("这个站点还没获得信任", message = "先信任配置，代码站点才会加载。")
        search.active -> SearchResults(search, site.uid, open)
        pane.folders.isNotEmpty() -> FolderResults(pane, open)
        else -> SiteResults(pane, open)
    }
}

@Composable
private fun SiteResults(pane: SitePane, open: (VodItem) -> Unit) {
    val home = pane.home
    Row(horizontalArrangement = Arrangement.spacedBy(TvDimens.spaceSm)) {
        CategoryChip(pane, "", "推荐")
        home?.categories.orEmpty().forEach { cat -> CategoryChip(pane, cat.id, cat.name) }
    }
    pane.filters(pane.category).forEach { filter -> FilterChip(pane, filter) }
    if (pane.category.isEmpty()) {
        val error = pane.error
        if (error != null && home?.items.orEmpty().isEmpty()) TvEmptyState("这个站点暂时打不开", message = error)
        Cards(home?.items.orEmpty(), open)
    } else {
        val list = pane.list(pane.category, pane.picked(pane.category))
        LaunchedEffect(list) { pane.show(list) }
        PagedCards(list, open)
    }
}

@Composable
private fun FolderResults(pane: SitePane, open: (VodItem) -> Unit) {
    val current = pane.folders.last()
    Text(pane.folders.joinToString(" / ") { it.title }, color = IdjThemeColors.secondary, fontSize = TvDimens.textMeta)
    val list = pane.list(current.id)
    LaunchedEffect(list) { pane.show(list) }
    PagedCards(list, open)
}

@Composable
private fun PagedCards(list: VodListState, open: (VodItem) -> Unit) {
    LaunchedEffect(list) { list.ensure() }
    if (list.error != null && list.items.isEmpty()) TvEmptyState("这里暂时没有内容", message = list.error ?: "")
    Cards(list.items, open)
    if (list.hasMore) TvButton("tvbox:more:${list.tid}", if (list.loading) "加载中" else "加载更多", onClick = { list.load() })
}

@Composable
private fun CategoryChip(pane: SitePane, tid: String, name: String) {
    TvChip("tvbox:cat:$tid", name, onClick = {
        pane.category = tid
        pane.folders.clear()
        if (tid.isEmpty()) pane.show(null) else pane.show(pane.list(tid, pane.picked(tid)))
    }, isSelected = pane.category == tid && pane.folders.isEmpty())
}

@Composable
private fun FilterChip(pane: SitePane, filter: VodFilter) {
    val host = LocalTvOverlayHost.current
    val current = pane.picked(pane.category)[filter.key].orEmpty()
    val label = filter.options.firstOrNull { it.first == current }?.second ?: "全部"
    TvChip("tvbox:filter:${pane.category}:${filter.key}", "${filter.name}：$label", onClick = {
        host.menu(filter.name, null, listOf(TvMenuOption("tvbox:filter:all:${filter.key}", "全部", isSelected = current.isEmpty()) {
            pane.pick(pane.category, filter.key, "")
        }) + filter.options.map { (value, name) ->
            TvMenuOption("tvbox:filter:${filter.key}:$value", name, isSelected = value == current) {
                pane.pick(pane.category, filter.key, value)
            }
        })
    }, isSelected = current.isNotEmpty())
}

@Composable
private fun SearchResults(search: SearchPane, uid: String, open: (VodItem) -> Unit) {
    val shown = if (search.only.isEmpty()) search.items else search.items.filter { it.uid == search.only }
    if (search.all) Text("已返回 ${search.done} / ${search.total} 个站点", color = IdjThemeColors.secondary, fontSize = TvDimens.textMeta)
    if (search.error != null && shown.isEmpty()) TvEmptyState("没有找到结果", message = search.error ?: "")
    else if (shown.isEmpty() && !search.loading) TvEmptyState("没有找到「${search.submitted}」", message = "换个关键词，或确认站点支持搜索。")
    Cards(shown, open)
    if (!search.all) TvButton("tvbox:search:more", if (search.loading) "加载中" else "加载更多", onClick = { search.more(uid) })
}

@Composable
private fun Cards(items: List<VodItem>, open: (VodItem) -> Unit) {
    items.chunked(5).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(TvDimens.spaceMd)) {
            row.forEach { item ->
                val key = "tvbox:card:${item.sid}"
                if (item.action.isNotEmpty() || (item.folder && item.cover.isEmpty())) {
                    TvButton(key, if (item.action.isNotEmpty()) "执行 ${item.title}" else item.title, onClick = { open(item) })
                } else {
                    TvPosterCard(item.series(), key = key, onClick = { open(item) })
                }
            }
        }
    }
}

@Composable
private fun LiveColumn(model: TVBoxHubModel, live: TVBoxLiveRef?) {
    val navigate = LocalTvNavigate.current
    val host = LocalTvOverlayHost.current
    val toast = LocalTvToast.current
    val store = IdjApp.instance.tvbox
    val scope = rememberCoroutineScope()
    if (live == null) {
        TvEmptyState("没有可播放的直播源", message = "到配置页打开直播开关。")
        return
    }
    val pane = model.live(live.uid)
    LaunchedEffect(live.uid) { pane.ensure() }
    val unlocked = store.state.unlocked[pane.uid]
    LaunchedEffect(unlocked) { pane.show() }
    val favorites = store.state.favorites
    Text(live.live.name, color = IdjThemeColors.text, fontSize = TvDimens.textTitle, fontWeight = FontWeight.Bold, maxLines = 1)
    val groups = listOf(LivePane.ALL, LivePane.FAVORITES) + pane.data?.list?.groups.orEmpty().map { it.name }
    Row(horizontalArrangement = Arrangement.spacedBy(TvDimens.spaceSm)) {
        groups.forEach { id ->
            val target = pane.data?.list?.groups?.firstOrNull { it.name == id }
            val label = if (target != null && pane.locked(target)) "${target.name}（已锁）" else LivePane.label(id)
            TvChip("tvbox:group:$id", label, onClick = {
                if (target != null && pane.locked(target)) {
                    openTextEntry(host, TvTextEntrySpec("分组密码", placeholder = "输入后解锁这个分组", isSecret = true) { text ->
                        if (text == target.pass) {
                            store.unlock(pane.uid, target.name)
                            scope.launch { pane.show(); pane.group = target.name }
                        } else toast.show("密码不对")
                    })
                } else pane.group = id
            }, isSelected = pane.group == id)
        }
    }
    val shown = pane.rows.filter { row ->
        row.number > 0 && when (pane.group) {
            LivePane.ALL -> true
            LivePane.FAVORITES -> row.channel.name in favorites
            else -> row.group.name == pane.group
        }
    }
    if (pane.error != null && shown.isEmpty()) TvEmptyState("直播列表暂时打不开", message = pane.error ?: "")
    else if (shown.isEmpty() && !pane.loading) {
        TvEmptyState(if (pane.group == LivePane.FAVORITES) "还没有收藏的频道" else "没有频道", message = "换一个分组，或到配置页检查这个直播源。")
    }
    TvListGroup {
        shown.forEach { row ->
            val sid = app.iduanju.core.tvbox.TVBoxId.live(live.uid)
            val favorite = row.channel.name in favorites
            TvListRow("tvbox:channel:${row.number}:${row.channel.name}", "${row.number}  ${row.channel.name}", {
                Catalog.rememberChannel(sid, LiveKey(row.number, row.group.name, row.channel.name, row.channel.urls.firstOrNull().orEmpty()))
                navigate(Routes.player(sid, row.number))
            }, subtitle = if (favorite) "已收藏" else null, trailing = {
                TvButton("tvbox:fav:${row.number}:${row.channel.name}", if (favorite) "取消收藏" else "收藏", onClick = { store.toggleFavorite(row.channel.name) })
            })
        }
    }
}
