# Android TV 设置对齐与 TVBox / CMS 适配 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 让安卓电视端「片源管理 / 我的」里能操作的设置与安卓触屏端尽量使用同一份偏好，并让电视端能用遥控器浏览、搜索和播放苹果 CMS 采集站与 TVBox 点播 / 直播。

**Architecture:** 不新写数据层。18+、CMS 开关、TVBox 开关、播放与弹幕偏好继续走 `CMSStore`、`SettingsStore`、`PlayerPrefs`、`DanmakuPrefs`。采集站实现为 `TvSource`，首页货架、找剧和搜索因此自动吃到同一条路径；详情和播放继续走已有的 `Catalog`（`cms:` 与 TVBox id 都已接通）。TVBox 继续用 `TVBoxStore` 与 `TVBoxHubModel`，只新增遥控器界面，不改触屏页。

**Tech Stack:** Kotlin、Jetpack Compose、现有 `tvFocus` 焦点系统、`MacCMS`、`TVBoxStore` / `TVBoxHubModel`、JUnit。

## Global Constraints

- 同一个 APK。电视代码放在 `app.iduanju.ui.tv`，不改 `MainActivity` 和触屏页的交互。
- 偏好键保持现状：`cms.adultUnlocked`、`stv.sources.enableCMS`、`stv.home.showTVBox`、`stv.home.showChannels`、`stv.home.showManga`、`stv.home.showNovel`、`stv.home.showMusic`、`stv.tvbox.allowJar`、`stv.tvbox.blockJarSo`。
- 开启「显示成人片源」必须先确认，确认文案为「我已年满 18 周岁」。关闭不需要确认。
- 成人开关打开后，内容过滤词表仍然生效。未成年与非自愿词表继续由 `ContentFilter` 丢弃结果。
- 插件页里的「添加采集站」只接受 `MacCMS.normalize` 能通过的 https 域名。http / IP 采集接口只走 TVBox 的 `addManualSite`。
- 首页 CMS 页不收录 `origin` 以 `TVBox` 开头的站点（与 `HomeFeedModel.allManageableHomePages` 一致），那些站点只出现在 TVBox。
- 焦点键就是 `testTag`。列表行用 `TvListRow`，开关用 `TvToggleSwitch`，确认用 `TvOverlayHost.confirm`，文本用 `openTextEntry`。
- 漫画、小说、音乐浏览页、Telegram 频道工作台、插件账号登录、离线下载不在本次范围。对应开关仍要出现，并写明它们同步触屏界面。
- 不改 TVBox 爬虫引擎、JAR 沙箱和同步协议。

---

## 文件结构

- Create: `android/app/src/main/java/app/iduanju/ui/tv/source/CmsTvSource.kt` — 把一个 `CMSSite` 适配成 `TvSource`。
- Modify: `android/app/src/main/java/app/iduanju/ui/tv/source/TvSourceRepo.kt` — 启用 CMS 时把可见采集站并进片源列表。
- Modify: `android/app/src/main/java/app/iduanju/ui/tv/home/TvHomeState.kt` — CMS 首页不再标成不支持，按分类生成子榜。
- Modify: `android/app/src/main/java/app/iduanju/ui/tv/home/TvHomeParts.kt` — CMS 货架走 `MacCMS.list`。
- Modify: `android/app/src/main/java/app/iduanju/ui/tv/home/TvHomeScreen.kt` — 去掉 CMS 的空状态分支。
- Create: `android/app/src/main/java/app/iduanju/ui/tv/sources/TvSourceSettings.kt` — 片源管理里与触屏端对齐的设置分组。
- Modify: `android/app/src/main/java/app/iduanju/ui/tv/sources/TvSourcesScreen.kt` — 挂上设置分组，播放设置只保留一处。
- Create: `android/app/src/main/java/app/iduanju/ui/tv/mine/TvContentFilterScreen.kt` — 三组词表。
- Create: `android/app/src/main/java/app/iduanju/ui/tv/mine/TvLicensesScreen.kt` — 开源许可列表。
- Modify: `android/app/src/main/java/app/iduanju/ui/tv/mine/TvMineScreen.kt` — 增加内容过滤、开源许可、维护操作。
- Modify: `android/app/src/main/java/app/iduanju/ui/tv/TvRoutes.kt`、`TvNavHost.kt`、`TvRail.kt` — 新路由；`showTVBoxTab` 为真时侧栏增加 TVBox。
- Create: `android/app/src/main/java/app/iduanju/ui/tv/tvbox/TvTvBoxScreen.kt` — 点播 / 直播遥控器首页。
- Create: `android/app/src/main/java/app/iduanju/ui/tv/tvbox/TvTvBoxConfigScreen.kt` — 配置、信任、站点开关、手动加站。
- Test: `android/app/src/test/java/app/iduanju/ui/tv/source/CmsTvSourceTest.kt`
- Test: `android/app/src/test/java/app/iduanju/ui/tv/source/TvSourceRepoCmsTest.kt`
- Test: `android/app/src/test/java/app/iduanju/ui/tv/home/TvHomeCmsPageTest.kt`

触屏的 `SourcesScreen.kt`、`TVBoxHubScreen.kt`、`TVBoxConfigScreen.kt` 不改行为。电视设置调用它们已经在调用的 store 方法。

---

### Task 1: 采集站适配成电视片源

**Files:**
- Create: `android/app/src/main/java/app/iduanju/ui/tv/source/CmsTvSource.kt`
- Test: `android/app/src/test/java/app/iduanju/ui/tv/source/CmsTvSourceTest.kt`

**Interfaces:**
- Consumes: `CMSSite`、`MacCMS.list`、`MacCMS.search`、`MacCMS.fetchCategories`、`HGPanel`、`HGFilterRow`、`HGFilterOption`、`TvSource`
- Produces: `class CmsTvSource(val site: CMSSite) : TvSource`，id 为 `"cms:${site.key}"`。`rank(boardId, page)` 与 `filteredList` 的分类 id 就是 `CMSCategory.id`，空字符串表示「最新」。`filteredList` 把 `offset <= 0` 当成第 1 页，否则把 `offset` 当成页码，与 `MacCMS.page` 返回的 `nextOffset` 一致。

- [ ] **Step 1: Write the failing test**

```kotlin
package app.iduanju.ui.tv.source

import app.iduanju.core.cms.CMSSite
import app.iduanju.core.cms.MacCMS
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CmsTvSourceTest {
    private val site = CMSSite("abc", "示例采集", "https://cms.example/api.php/provide/vod/", categories = listOf(
        app.iduanju.core.cms.CMSCategory("6", "电影"),
    ))

    @After fun tearDown() { MacCMS.fixture = null }

    @Test fun boardsAndSearchUseTheCmsApi() = runBlocking {
        MacCMS.fixture = { url ->
            when {
                url.contains("wd=") -> """{"code":1,"page":1,"pagecount":1,"list":[{"vod_id":7,"vod_name":"示例剧","vod_pic":"https://img.example/a.jpg","type_name":"电影"}]}"""
                url.contains("t=6") -> """{"code":1,"page":1,"pagecount":3,"list":[{"vod_id":8,"vod_name":"分类剧","type_name":"电影"}]}"""
                else -> """{"code":1,"page":1,"pagecount":1,"list":[{"vod_id":1,"vod_name":"最新剧","type_name":"电影"}]}"""
            }
        }
        val source = CmsTvSource(site)
        assertEquals("cms:abc", source.id)
        assertEquals(listOf("", "6"), source.boards.map { it.id })
        assertEquals("cms:abc:1", source.rank("").items.single().seriesId)
        assertEquals("cms:abc:8", source.rank("6").items.single().seriesId)
        assertEquals("cms:abc:7", source.search("示例").items.single().seriesId)
        assertEquals(listOf("6"), source.filterPanel().rows.single().items.map { it.id }.filter { it.isNotEmpty() })
        val page = source.filteredList(listOf("6"), offset = 0)
        assertEquals(2, page.nextOffset)
        assertTrue(page.hasMore)
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `cd android && ./gradlew :app:testDebugUnitTest --tests app.iduanju.ui.tv.source.CmsTvSourceTest`

Expected: FAIL，`CmsTvSource` 未定义。

- [ ] **Step 3: Write minimal implementation**

```kotlin
package app.iduanju.ui.tv.source

import app.iduanju.core.cms.CMSCategory
import app.iduanju.core.cms.CMSSite
import app.iduanju.core.cms.MacCMS
import app.iduanju.core.hongguo.HGFilterOption
import app.iduanju.core.hongguo.HGFilterRow
import app.iduanju.core.hongguo.HGPage
import app.iduanju.core.hongguo.HGPanel
import app.iduanju.core.hongguo.HGSeries
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 苹果 CMS 采集站。榜单 id 即分类 id，空字符串是「最新」。 */
class CmsTvSource(val site: CMSSite) : TvSource("cms:${site.key}", site.name) {
    override val categories: List<CMSCategory>
        get() = listOf(CMSCategory("", "最新")) + site.categories

    override val boards: List<TvBoard>
        get() = categories.map { TvBoard(it.id, it.name) }

    override suspend fun loadBoards(): List<TvBoard> = withContext(Dispatchers.IO) {
        if (site.categories.isEmpty()) {
            runCatching { MacCMS.fetchCategories(site.api) }.getOrNull()
                ?.takeIf { it.isNotEmpty() }
                ?.let { app.iduanju.IdjApp.instance.cms.cacheCategories(site.key, it) }
        }
        boards
    }

    override suspend fun rank(boardId: String, page: Int, offset: Int?, sessionId: String?, seenIds: List<String>): HGPage =
        withContext(Dispatchers.IO) { MacCMS.list(site, boardId, page.coerceAtLeast(1)) }

    override suspend fun filterPanel(genre: String): HGPanel = HGPanel(listOf(
        HGFilterRow("t", "分类", 0, categories.map { HGFilterOption(it.id, it.name) }),
    ))

    override suspend fun filteredList(filterIds: List<String>, offset: Int, sessionId: String?, seenIds: List<String>): HGPage =
        rank(filterIds.firstOrNull { it.isNotEmpty() }.orEmpty(), page = if (offset <= 0) 1 else offset)

    override suspend fun search(keyword: String, page: Int): HGPage =
        withContext(Dispatchers.IO) { MacCMS.search(site, keyword, page.coerceAtLeast(1)) }

    override suspend fun suggestions(keyword: String): List<HGSeries> =
        runCatching { search(keyword, 1).items.take(8) }.getOrDefault(emptyList())
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `cd android && ./gradlew :app:testDebugUnitTest --tests app.iduanju.ui.tv.source.CmsTvSourceTest`

Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/app/iduanju/ui/tv/source/CmsTvSource.kt android/app/src/test/java/app/iduanju/ui/tv/source/CmsTvSourceTest.kt
git commit -m "feat(tv): 将苹果 CMS 采集站适配为电视片源"
```

---

### Task 2: 搜索、找剧和首页使用采集站

**Files:**
- Modify: `android/app/src/main/java/app/iduanju/ui/tv/source/TvSourceRepo.kt`
- Modify: `android/app/src/main/java/app/iduanju/ui/tv/home/TvHomeState.kt`
- Modify: `android/app/src/main/java/app/iduanju/ui/tv/home/TvHomeParts.kt`
- Modify: `android/app/src/main/java/app/iduanju/ui/tv/home/TvHomeScreen.kt`
- Test: `android/app/src/test/java/app/iduanju/ui/tv/home/TvHomeCmsPageTest.kt`

**Interfaces:**
- Consumes: `CmsTvSource`、`IdjApp.instance.settings.enableCMS`、`IdjApp.instance.cms.visibleSites`、`MacCMS.list`
- Produces: `internal fun cmsHomePage(ref: HomePageRef, site: CMSSite): TvHomePage`。`TvSourceRepo.enabled()` 在视频插件之后追加已启用、非 TVBox 来源的采集站。`HomeBoardLoaders` 对没有 `BoardSpec` 的 CMS 货架调用 `MacCMS.list` 并 `BoardCache.seed`。

- [ ] **Step 1: Write the failing home-page test**

先把 CMS 首页分页抽成不依赖 `HomeFeedState` 的函数，测试只调用它：

```kotlin
internal fun cmsHomePage(ref: app.iduanju.ui.home.HomePageRef, site: app.iduanju.core.cms.CMSSite): TvHomePage {
    val cats = listOf(app.iduanju.core.cms.CMSCategory("", "最新")) + site.categories
    val tabs = cats.map { cat ->
        val board = TvHomeBoard("cms:${site.key}:${cat.id}", cat.name)
        TvHomeTab("cms:${site.key}:tab:${cat.id}", cat.name, listOf(board))
    }
    return TvHomePage(ref.key, ref.label, tabs, ref = ref)
}
```

测试：

```kotlin
package app.iduanju.ui.tv.home

import app.iduanju.core.cms.CMSCategory
import app.iduanju.core.cms.CMSSite
import app.iduanju.ui.home.HomePageKind
import app.iduanju.ui.home.HomePageRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class TvHomeCmsPageTest {
    @Test fun cmsPageBecomesCategoryTabs() {
        val site = CMSSite("abc", "采集甲", "https://cms.example/api.php/provide/vod/", categories = listOf(CMSCategory("6", "电影")))
        val ref = HomePageRef("cms:abc", "采集甲", site, HomePageKind.CMS)
        val page = cmsHomePage(ref, site)
        assertFalse(page.isUnsupported)
        assertEquals(listOf("最新", "电影"), page.tabs.map { it.label })
        assertEquals("cms:abc:", page.tabs[0].boards.single().id)
        assertEquals("cms:abc:6", page.tabs[1].boards.single().id)
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `cd android && ./gradlew :app:testDebugUnitTest --tests app.iduanju.ui.tv.home.TvHomeCmsPageTest`

Expected: FAIL，页面仍是 `isUnsupported = true` 且没有子榜。

- [ ] **Step 3: Implement repo, home tabs, and shelf loading**

`TvSourceRepo.enabled()` 在插件列表之后追加：

```kotlin
fun enabled(): List<TvSource> {
    val app = IdjApp.instance
    val adult = app.cms.adultUnlocked
    val plugins = app.plugins.videoPlugins(adult)
        .filter { it.enabled && (it.type == "video" || it.type == "shortdrama") }
        .map { PluginTvSource(it) }
    val cms = if (!app.settings.enableCMS) emptyList() else app.cms.visibleSites
        .filterNot { it.origin.equals("TVBox", ignoreCase = true) || it.origin.startsWith("TVBox") }
        .map { CmsTvSource(it) }
    val real = plugins + cms
    return real.ifEmpty { fixtureLoader?.invoke().orEmpty() }
}

fun isShowVisible(sid: String): Boolean {
    MacCMS.parseSid(sid)?.let { (key, _) ->
        val app = IdjApp.instance
        return app.settings.enableCMS && app.cms.visibleSites.any { it.key == key && !it.origin.startsWith("TVBox") }
    }
    if (app.iduanju.core.tvbox.TVBoxId.isTVBox(sid)) return IdjApp.instance.settings.showTVBoxTab
    val pid = PluginVideo.pluginId(sid)
    return pid == null || enabled().any { it.id == pid }
}
```

`pageOf` 的 `is CMSSite` 分支改为 `return cmsHomePage(ref, target)`，使用 Step 1 的函数。`isUnsupported` 保持数据类默认值 `false`。

`TvHomeParts.loadBoard` 在 `board.spec` 与夹具之后增加：

```kotlin
val site = page.ref?.target as? app.iduanju.core.cms.CMSSite ?: return
if (BoardCache.items.containsKey(board.id)) return
val categoryId = board.id.removePrefix("cms:${site.key}:")
val items = try {
    withContext(Dispatchers.IO) { app.iduanju.core.cms.MacCMS.list(site, categoryId, 1).items }
} catch (e: kotlinx.coroutines.CancellationException) {
    throw e
} catch (_: Exception) {
    emptyList()
}
BoardCache.seed(board.id, items)
```

`TvHomeScreen` 里 `if (page.isUnsupported) HomeUnsupportedPage(page.label)` 删除。`HomeUnsupportedPage` 若再无引用，一并删除。首页打开 CMS 剧仍走现有 `Routes.detail`，`Catalog.detail` 已能解析 `cms:`。

搜索页和找剧页不要单独改请求。它们读 `TvSourceRepo.enabled()`，采集站会以 `search:source:cms:<key>`、`discover:source:cms:<key>` 出现。秒选「全站」会并发搜到采集站。

- [ ] **Step 4: Run tests**

Run: `cd android && ./gradlew :app:testDebugUnitTest --tests app.iduanju.ui.tv.home.TvHomeCmsPageTest --tests app.iduanju.ui.tv.source.CmsTvSourceTest`

Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/app/iduanju/ui/tv/source/TvSourceRepo.kt android/app/src/main/java/app/iduanju/ui/tv/home/TvHomeState.kt android/app/src/main/java/app/iduanju/ui/tv/home/TvHomeParts.kt android/app/src/main/java/app/iduanju/ui/tv/home/TvHomeScreen.kt android/app/src/test/java/app/iduanju/ui/tv/home/TvHomeCmsPageTest.kt
git commit -m "feat(tv): 在首页、搜索和找剧中显示已启用的采集站"
```

---

### Task 3: 片源管理补齐触屏端可操作项

**Files:**
- Create: `android/app/src/main/java/app/iduanju/ui/tv/sources/TvSourceSettings.kt`
- Modify: `android/app/src/main/java/app/iduanju/ui/tv/sources/TvSourcesScreen.kt`

**Interfaces:**
- Consumes: `SettingsStore.updateShowChannelsTab`、`updateShowMangaTab`、`updateShowNovelTab`、`updateShowMusicTab`、`updateShowTVBoxTab`、`updateEnableCMS`、`CMSStore.adultUnlocked`、`PlayerPrefs`、`DanmakuPrefs`、`HLSAdFilter.enabled`、`settings.prefetchEnabled`、`settings.playbackCacheMB`、`settings.adStripEnabled`、`tvbox.jarSandboxBytes`、`tvbox.purgeJarSandboxAndResidue`、`tvbox.unloadJars`、`cms.add`
- Produces: `TvSourceSettings(host, toast)` 组合块，插入 `SourcesMain` 末尾。原来的 `PlaybackSection` 删除，避免倍速和自动连播出现两次。

- [ ] **Step 1: Add the settings sections**

在 `TvSourceSettings.kt` 用现有 `TvGroupHeader`、`TvListGroup`、`TvListRow`、`TvToggleSwitch` 做五个分组。开关行的 OK 直接翻转，焦点留在原 key。

分组与文案：

| key | 标题 | 行为 |
| --- | --- | --- |
| `sources:channels` | 频道 | `updateShowChannelsTab`。副标题：同步触屏首页「频道」标签。电视端不提供频道工作台。 |
| `sources:manga` | 漫画 | `updateShowMangaTab`。副标题写明只同步触屏首页。 |
| `sources:novel` | 底部小说入口 | `updateShowNovelTab`。副标题写明只同步触屏底部栏。 |
| `sources:music` | 底部音乐入口 | `updateShowMusicTab`。副标题写明只同步触屏底部栏。 |
| `sources:tvbox` | 显示 TVBox | `updateShowTVBoxTab`。打开后侧栏出现 TVBox；关闭时调用 `tvbox.unloadJars()`。 |
| `sources:tvbox:purge` | 清理 TVBox 历史残留 | 仅当 `jarSandboxBytes() > 0` 显示。确认后调用 `purgeJarSandboxAndResidue()`，toast 报告释放量。 |
| `sources:cms` | 启用苹果 CMS 采集站 | `updateEnableCMS`。副标题：开启后首页、搜索和找剧显示采集站。 |
| `sources:cms:add` | 添加采集站 | 仅 `enableCMS` 为真时显示。连续两个 `openTextEntry`：名称、接口地址。提交时 `cms.add(name, api, adult = false, origin = "manual")`。`MacCMS.normalize` 失败时 toast 显示异常信息，并提示 http / IP 请到 TVBox 手动加站。 |
| `sources:adult` | 显示成人片源 | 关闭直接写 `adultUnlocked = false`。打开先 `host.confirm("显示成人片源？", "仅限年满 18 周岁的用户。开启后你自行安装的成人片源、频道与漫画插件才会显示；可随时在这里关闭。", "我已年满 18 周岁") { adultUnlocked = true }`。 |
| `sources:speed` | 默认倍速 | 沿用现在的倍速菜单，选项 `0.75, 1.0, 1.25, 1.5, 2.0`。 |
| `sources:autonext` | 自动连播下一集 | `PlayerPrefs.setAutoNext` |
| `sources:autonext-drama` | 播完连刷推荐 | `PlayerPrefs.setAutoContinueNextDrama` |
| `sources:adstrip` | 去广告 | 同时写 `HLSAdFilter.enabled` 与 `settings.adStripEnabled` |
| `sources:prefetch` | 预加载下一集 | `settings.prefetchEnabled` |
| `sources:cache` | 播放缓存上限 | OK 打开菜单，100 到 2000，步长 100，写入 `settings.playbackCacheMB` |
| `sources:danmaku` | 默认开启弹幕 | `PlayerPrefs.setDanmaku` |
| `sources:danmaku:area` | 弹幕显示区域 | 菜单项为 `DanmakuPrefs.AREA_STEPS`，写入 `DanmakuPrefs.areaLevel` |
| `sources:danmaku:speed` | 弹幕滚动速度 | 菜单项为 `DanmakuPrefs.SPEED_LABELS`，写入 `DanmakuPrefs.speedLevel` |
| `sources:danmaku:opacity` | 弹幕不透明度 | 菜单 20% 到 100%，步长 5%，写入 `DanmakuPrefs.opacity` |
| `sources:danmaku:font` | 弹幕字号缩放 | 菜单对应 `fontScale` 0.65 到 1.40、步长 0.05 |
| `sources:danmaku:avoid` | 防挡字幕 | `DanmakuPrefs.avoidSubtitle` |

`SourcesMain` 末尾改为调用 `TvSourceSettings`，删除原来的 `PlaybackSection`。插件开关、订阅和「从网址添加」保持不动。从网址添加已经能导入 TVBox，导入成功时继续 `updateShowTVBoxTab(true)`。

读取偏好时用 `remember` 的 `mutableStateOf`，并在点击后更新本地状态，这样开关立刻重绘。`adultUnlocked` 和 `enableCMS` 直接读 store 的 `mutableState`，Compose 会重组。

- [ ] **Step 2: Compile**

Run: `cd android && ./gradlew :app:compileDebugKotlin`

Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Commit**

```bash
git add android/app/src/main/java/app/iduanju/ui/tv/sources/TvSourceSettings.kt android/app/src/main/java/app/iduanju/ui/tv/sources/TvSourcesScreen.kt
git commit -m "feat(tv): 片源管理补齐成人内容、采集站与播放设置"
```

---

### Task 4: 「我的」补齐词表、许可和维护

**Files:**
- Create: `android/app/src/main/java/app/iduanju/ui/tv/mine/TvContentFilterScreen.kt`
- Create: `android/app/src/main/java/app/iduanju/ui/tv/mine/TvLicensesScreen.kt`
- Modify: `android/app/src/main/java/app/iduanju/ui/tv/mine/TvMineScreen.kt`
- Modify: `android/app/src/main/java/app/iduanju/ui/tv/TvRoutes.kt`
- Modify: `android/app/src/main/java/app/iduanju/ui/tv/TvNavHost.kt`

**Interfaces:**
- Consumes: `ContentFilterStore.save`、`resetToDefaults`、`ContentFilter.parse`、`ContentFilter.encode`、`LicensesScreen` 里已有的许可条目
- Produces: 路由 `content-filter`、`licenses`。`mine:row:filter`、`mine:row:licenses`、`mine:row:reload`、`mine:row:clear-covers`、`mine:row:clear-playback`

- [ ] **Step 1: Add routes and mine rows**

`TvRoutes` 增加：

```kotlin
const val CONTENT_FILTER = "content-filter"
const val LICENSES = "licenses"
```

`TvNavHost` 注册 `TvContentFilterScreen()` 与 `TvLicensesScreen()`。

`TvMineScreen` 的「片源与更新」分组，在片源管理后面增加：

```kotlin
TvListRow("mine:row:filter", "内容过滤词表", { navigate(TvRoutes.CONTENT_FILTER) }, icon = TvIcon.Extension, subtitle = "自维护未成年人与非自愿题材词表，保存后立即生效", trailing = { TextTrailing(if (IdjApp.instance.contentFilter.isDefault) "默认" else "已自定义") })
TvListRow("mine:row:licenses", "开源许可", { navigate(TvRoutes.LICENSES) }, icon = TvIcon.File)
```

新增分组「维护」：

```kotlin
TvListRow("mine:row:reload", "重载插件运行时", {
    scope.launch(Dispatchers.IO) { IdjApp.instance.plugins.reloadFromDisk() }
    toast.show("已重载所有插件运行时")
}, icon = TvIcon.Refresh)
TvListRow("mine:row:clear-covers", "清空封面缓存", {
    scope.launch {
        val loader = coil.Coil.imageLoader(ctx)
        loader.memoryCache?.clear()
        withContext(Dispatchers.IO) { loader.diskCache?.clear() }
        toast.show("封面缓存已清空")
    }
}, icon = TvIcon.Delete)
TvListRow("mine:row:clear-playback", "清空播放缓存", {
    scope.launch(Dispatchers.IO) { java.io.File(ctx.cacheDir, "hg-play").deleteRecursively() }
    toast.show("播放缓存已清空")
}, icon = TvIcon.Delete)
```

不增加「下载管理」。触屏端该项只提示暂不支持，电视端不放一个不能用的入口。

- [ ] **Step 2: Content filter screen**

三行，每行 OK 打开 `openTextEntry`。`TvTextEntry` 是单行，词表是多行，所以提交框的说明写「词与词之间用换行或逗号分隔」，保存前把逗号换成换行再 `ContentFilter.parse`。

```kotlin
@Composable
fun TvContentFilterScreen() {
    val store = IdjApp.instance.contentFilter
    val host = LocalTvOverlayHost.current
    val toast = LocalTvToast.current
    TvPage(routeKey = TvRoutes.CONTENT_FILTER, initialFocus = { "filter:cjk" }) {
        TvPageShell {
            Column(verticalArrangement = Arrangement.spacedBy(TvDimens.spaceLg)) {
                Text("内容过滤词表", color = IdjThemeColors.text, fontSize = TvDimens.textDisplay, fontWeight = FontWeight.ExtraBold)
                Text("插件、采集站、TVBox 与黄果的结果都会按这三组词过滤。清空一组即关闭该组。词表只保存在本机。", color = IdjThemeColors.secondary, fontSize = TvDimens.textMeta)
                TvListGroup {
                    FilterRow("filter:cjk", "未成年相关 · 中文", store.cjk) { store.save(it, store.latin, store.nonConsent); toast.show("已保存") }
                    FilterRow("filter:latin", "未成年相关 · 拉丁字母", store.latin) { store.save(store.cjk, it, store.nonConsent); toast.show("已保存") }
                    FilterRow("filter:nonconsent", "非自愿题材", store.nonConsent) { store.save(store.cjk, store.latin, it); toast.show("已保存") }
                    TvListRow("filter:reset", "恢复默认", {
                        host.confirm("恢复默认词表？", "当前三组词会被随包默认值覆盖。", "恢复默认") {
                            store.resetToDefaults(); toast.show("已恢复默认词表")
                        }
                    }, isDanger = true)
                }
            }
        }
    }
}
```

`FilterRow` 的副标题显示 `"${words.size} 词"`，0 词显示「该组当前不过滤」。编辑时把 `ContentFilter.encode(words)` 放进输入框，提交时 `ContentFilter.parse(text.replace(',', '\n'))`。

- [ ] **Step 3: Licenses screen**

把 `LicensesScreen.kt` 里的 `license(...)` 调用抽成 `internal val AppLicenses: List<LicenseEntry>`，触屏页改为读这个列表，条目文字不变。电视页用 `TvListRow("license:$index", entry.name, {}, subtitle = entry.license + " · " + entry.note)`，OK 不导航。

- [ ] **Step 4: Compile**

Run: `cd android && ./gradlew :app:compileDebugKotlin`

Expected: BUILD SUCCESSFUL

- [ ] **Step 5: Commit**

```bash
git add android/app/src/main/java/app/iduanju/ui/tv/mine android/app/src/main/java/app/iduanju/ui/tv/TvRoutes.kt android/app/src/main/java/app/iduanju/ui/tv/TvNavHost.kt android/app/src/main/java/app/iduanju/ui/profile/LicensesScreen.kt
git commit -m "feat(tv): 我的页面补齐内容过滤、开源许可与维护操作"
```

---

### Task 5: 侧栏进入 TVBox，并用遥控器浏览点播和直播

**Files:**
- Modify: `android/app/src/main/java/app/iduanju/ui/tv/TvRoutes.kt`
- Modify: `android/app/src/main/java/app/iduanju/ui/tv/TvRail.kt`
- Modify: `android/app/src/main/java/app/iduanju/ui/tv/TvNavHost.kt`
- Create: `android/app/src/main/java/app/iduanju/ui/tv/tvbox/TvTvBoxScreen.kt`

**Interfaces:**
- Consumes: `TVBoxHubModel`、`TVBoxStore.visibleSites`、`visibleLives`、`setLastSite`、`setLastLive`、`toggleFavorite`、`SitePane`、`LivePane`、`VodItem`
- Produces: 路由 `tv-tvbox`、`tv-tvbox-config`。侧栏 key `rail:tvbox`，仅 `settings.showTVBoxTab` 为真时插入在「找剧」和「我的」之间。一级 Tab 使用与现有 Tab 相同的 `saveState` / `restoreState`。

- [ ] **Step 1: Register the tab**

`TvRoutes`：

```kotlin
const val TVBOX = "tv-tvbox"
const val TVBOX_CONFIG = "tv-tvbox-config"
```

`TvRail` 的 `RailTabs` 改为函数，读取 `IdjApp.instance.settings.showTVBoxTab`：

```kotlin
@Composable
private fun railTabs(): List<RailTab> {
    val showTvBox = IdjApp.instance.settings.showTVBoxTab
    return buildList {
        add(RailTab(TvRoutes.SEARCH, "搜索", TvIcon.Search))
        add(RailTab(TvRoutes.HOME, "首页", TvIcon.Home))
        add(RailTab(TvRoutes.DISCOVER, "找剧", TvIcon.Grid))
        if (showTvBox) add(RailTab(TvRoutes.TVBOX, "TVBox", TvIcon.Movie))
        add(RailTab(TvRoutes.MINE, "我的", TvIcon.Person))
    }
}
```

`TvNavHost` 把 `TVBOX` 注册成一级目的地，`TVBOX_CONFIG` 注册成二级页。一级切换逻辑若写死四个路由，把 `TVBOX` 加进同一份 `TABS` 列表。关闭开关时如果当前就在 `tv-tvbox`，导航回 `tv-home`。

- [ ] **Step 2: Build the hub shell**

页面是左右两栏，都标成 catch-all，左右键跨栏并回到另一栏上次的 key。左栏宽 280dp。

左栏：

- `tvbox:mode:vod` / `tvbox:mode:live` 两个 Chip，写入 `model.mode`。
- 点播时列出 `store.visibleSites(repo, adultUnlocked)`，key 为 `tvbox:site:<uid>`。OK 调用 `store.setLastSite`。
- 直播时列出 `store.visibleLives(repo)`，key 为 `tvbox:live:<uid>`。OK 调用 `store.setLastLive`。
- `tvbox:config` 进入配置页。
- 没有配置时只留 `tvbox:config`，文案「还没有 TVBox 配置」。

右栏点播：

- 使用 `viewModel<TVBoxHubModel>()`，进入页面时 `model.sync(repo)`。
- 分类 Chip 的 key 为 `tvbox:cat:<tid>`，数据来自当前 `SitePane`。
- 海报 key 为 `tvbox:card:<id>`。OK 调用现有详情路由，sid 用该 `VodItem` 在触屏 `TVBoxHubScreen` 里已经传给 `onOpenDetail` 的同一个 id。不要自己拼 id。
- 文件夹项 OK 后进入该 `SitePane` 的文件夹列表，返回先退出文件夹。
- 行尾或网格底部在 `hasMore` 时放 `tvbox:more`，OK 调用 `VodListState.load()`。
- 筛选 OK 打开侧栏菜单，选项来自 `SitePane` 当前分类的 `VodFilter`，选中后用与触屏 `FilterSheet` 相同的 `extend` 重新 `load(refresh = true)`。

右栏直播：

- 分组 Chip `tvbox:group:<name>`，频道行 `tvbox:channel:<number>`。
- OK 调用触屏直播行同一个 `onPlay(sid, index)`，播放器仍是 `TvPlayerScreen`。
- 频道行长按没有遥控器等价键，把收藏放在行尾 `tvbox:fav:<number>`，OK 调用 `store.toggleFavorite`。

信任：

- `repo.needsTrust` 时右栏顶部放 `tvbox:trust`。OK 弹出确认，同意则 `store.setTrust(repo.id, Trust.Trusted)`，拒绝则 `Trust.Denied`。文案沿用 `TrustDialog`。

搜索：

- 左栏 `tvbox:search` 打开 `openTextEntry`。提交后走 `SearchPane`，结果用同一套海报 key。空关键字回到分类。

加载、空和错误用 `TvEmptyState`。错误文案用 `app.iduanju.tvbox` 包内已有的公开异常文本；`errorText` 是 internal，电视页面写一个同文件私有函数：`e.message?.takeIf { it.isNotBlank() } ?: "加载失败"`。若 `SpiderErrors.text` 是 public，优先用它。

不要把触屏的 `clickable`、`DSPage`、状态栏 padding 搬进电视页。

- [ ] **Step 3: Compile**

Run: `cd android && ./gradlew :app:compileDebugKotlin`

Expected: BUILD SUCCESSFUL

- [ ] **Step 4: Commit**

```bash
git add android/app/src/main/java/app/iduanju/ui/tv/TvRoutes.kt android/app/src/main/java/app/iduanju/ui/tv/TvRail.kt android/app/src/main/java/app/iduanju/ui/tv/TvNavHost.kt android/app/src/main/java/app/iduanju/ui/tv/tvbox/TvTvBoxScreen.kt
git commit -m "feat(tv): 侧栏接入 TVBox 点播与直播"
```

---

### Task 6: TVBox 配置页适配遥控器

**Files:**
- Create: `android/app/src/main/java/app/iduanju/ui/tv/tvbox/TvTvBoxConfigScreen.kt`

**Interfaces:**
- Consumes: `TVBoxStore.importUrl`、`importText`、`refresh`、`select`、`rename`、`remove`、`removeDepot`、`openDepot`、`setTrust`、`setEnabled`、`setAllEnabled`、`setParse`、`setAllowLan`、`setDoh`、`addManualSite`、`testSpeed`、`stopSpeedTest`、`purgeJarSandboxAndResidue`、`SettingsStore.updateAllowTVBoxJar`、`updateBlockTVBoxJarSo`
- Produces: 配置页全部操作都能用方向键到达，并调用与 `TVBoxConfigScreen` 相同的 store 方法。

- [ ] **Step 1: Implement the config list**

页面用 `TvPage` + 纵向分组，不再使用触屏对话框。每一组一个 `TvListGroup`。

- `tvboxcfg:url`：`openTextEntry`，提交 `store.importUrl`。支持多仓；返回 `ImportResult.Depot` 时 toast「已添加多仓」，并刷新列表。
- `tvboxcfg:paste`：`openTextEntry` 提交 `store.importText`。
- `tvboxcfg:manual`：三个输入（名称、接口、是否成人）。成人勾选只在 `adultUnlocked` 为真时出现。提交 `store.addManualSite`。这里允许 http 和 IP，因为走的是 TVBox 导入而不是 `MacCMS.normalize`。
- 每个多仓 `tvboxcfg:depot:<id>`：OK 打开菜单「更新 / 移除 / 进入」。进入后再列出 `TVBoxDepotEntry`，OK 调用 `store.openDepot`。
- 每个配置 `tvboxcfg:repo:<id>`：OK 先 `store.select`。行尾菜单提供刷新、重命名、删除、信任或取消信任。删除前 `host.confirm`。
- 当前配置的站点 `tvboxcfg:site:<uid>`：OK 切换 `store.setEnabled`。分组头提供全开 / 全停，调用 `setAllEnabled`。代码站点在未信任时副标题写「需要信任后运行」，开关仍可保存，但 hub 不把它放进默认可播列表，这条规则已经在 `visibleSites` 与触屏选站逻辑里。
- 直播源 `tvboxcfg:live:<uid>`：同样 `setEnabled`。
- `tvboxcfg:speed`：OK 在 `store.testSpeed(visibleSites(...).map { it.uid })` 与 `stopSpeedTest()` 之间切换。测速结果写在对应站点副标题。
- `tvboxcfg:lan`：`store.setAllowLan`。
- `tvboxcfg:doh`：菜单为 `store.dohOptions()`，另加一项「系统默认」调用 `store.setDoh("")`。
- `tvboxcfg:parse`：菜单为当前配置的 `config.parses`，另加「自动（超级解析）」调用 `store.setParse(repo.id, "")`。
- `tvboxcfg:jar`：打开前确认。确认文案说明 JAR 在隔离进程中运行。同意后 `settings.updateAllowTVBoxJar(true)`，关闭时 `updateAllowTVBoxJar(false)` 并 `store.unloadJars()`。
- `tvboxcfg:jar-so`：`settings.updateBlockTVBoxJarSo`。
- `tvboxcfg:purge`：与片源管理同一清理函数。

文件选择器不作为电视主路径。没有文档选择器的设备不显示「从文件导入」。有选择器时可以保留一个 `ActivityResultContracts.OpenDocument` 行，失败则 toast「请改用网址或扫码」。扫码沿用片源管理已经使用的局域网输入。

所有失败 toast 使用异常 message。导入进行中把对应行的副标题改成「正在获取配置…」，完成后恢复。

- [ ] **Step 2: Compile**

Run: `cd android && ./gradlew :app:compileDebugKotlin`

Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Commit**

```bash
git add android/app/src/main/java/app/iduanju/ui/tv/tvbox/TvTvBoxConfigScreen.kt
git commit -m "feat(tv): TVBox 配置页支持遥控器导入、信任和站点开关"
```

---

### Task 7: 回归测试

**Files:**
- Test: `android/app/src/test/java/app/iduanju/ui/tv/source/CmsTvSourceTest.kt`（Task 1 已有）
- Test: `android/app/src/test/java/app/iduanju/ui/tv/home/TvHomeCmsPageTest.kt`（Task 2 已有）

- [ ] **Step 1: Run the focused unit tests and the existing core suite**

```bash
cd android && ./gradlew :app:testDebugUnitTest --tests app.iduanju.ui.tv.source.CmsTvSourceTest --tests app.iduanju.ui.tv.home.TvHomeCmsPageTest :core:testDebugUnitTest
```

Expected: BUILD SUCCESSFUL。`MacCMSTest` 与 `TVBoxImportTest` 仍通过。

- [ ] **Step 2: Compile both app variants that already exist**

Run: `cd android && ./gradlew :app:compileDebugKotlin`

Expected: BUILD SUCCESSFUL。不要求在没有电视设备的环境跑 `connectedDebugAndroidTest`。

- [ ] **Step 3: Manual path to record in the PR**

在电视或模拟器上用方向键核对这八步：

1. 我的 → 片源管理 → 显示成人片源。取消后开关仍关；确认「我已年满 18 周岁」后，成人插件出现在片源列表，再关闭后消失。
2. 打开「启用苹果 CMS」，添加一个 https 采集站。首页出现该站，左右键能切分类，海报能进详情并播放直链。
3. 搜索秒选里能选中该采集站。找剧的片源行也能选中它，筛选只有「分类」一行。
4. 打开「显示 TVBox」。侧栏出现 TVBox。关闭后侧栏消失，若当时停在 TVBox 则回到首页。
5. TVBox 配置页用网址导入一份含 CMS 站点的配置，信任后点播海报能进现有详情页，直播 OK 能进现有播放器。
6. 配置页的站点开关、全开全停、允许局域网、JAR 确认，与切回触屏后的 TVBox 配置页状态一致。
7. 片源管理里的倍速、自动连播、去广告、弹幕区域，切回触屏播放器后保持同一值。
8. 内容过滤清空「未成年相关 · 中文」并保存后，采集站结果不再按中文词表丢弃；恢复默认后重新丢弃。

- [ ] **Step 4: Commit only if a test or compile fix was required**

```bash
git add android
git commit -m "test(tv): 补齐采集站电视片源回归"
```

---

## Spec coverage

- 电视端可以打开和关闭 18+：Task 3 的 `sources:adult`。
- 设置可操作项与触屏端对齐：Task 3 覆盖片源管理里的功能开关、播放和弹幕；Task 4 覆盖内容过滤、开源许可和维护。漫画 / 小说 / 音乐 / 频道只同步触屏入口。下载和插件登录明确不做。
- 电视端支持 CMS：Task 1 和 Task 2 接通首页、搜索、找剧、详情。
- 电视端支持 TVBox 并适配遥控器：Task 5 和 Task 6。
- 触屏端行为不变：没有修改触屏组合逻辑，只把许可条目抽成共享列表。

## 不在本次计划里

- 电视端漫画、小说、音乐、Telegram 频道工作台。
- 插件账号登录。
- 离线下载。
- TVBox JAR 执行策略和爬虫引擎本身。
