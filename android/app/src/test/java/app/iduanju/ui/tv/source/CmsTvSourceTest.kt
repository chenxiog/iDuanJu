package app.iduanju.ui.tv.source

import app.iduanju.core.cms.CMSCategory
import app.iduanju.core.cms.CMSSite
import app.iduanju.core.cms.MacCMS
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CmsTvSourceTest {
    private val site = CMSSite(
        "abc",
        "示例采集",
        "https://cms.example/api.php/provide/vod/",
        categories = listOf(CMSCategory("6", "电影")),
    )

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
