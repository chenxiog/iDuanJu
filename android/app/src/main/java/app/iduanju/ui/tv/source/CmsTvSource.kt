package app.iduanju.ui.tv.source

import app.iduanju.IdjApp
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
                ?.let { IdjApp.instance.cms.cacheCategories(site.key, it) }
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
