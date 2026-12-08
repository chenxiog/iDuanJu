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
        val site = CMSSite(
            "abc",
            "采集甲",
            "https://cms.example/api.php/provide/vod/",
            categories = listOf(CMSCategory("6", "电影")),
        )
        val ref = HomePageRef("cms:abc", "采集甲", site, HomePageKind.CMS)
        val page = cmsHomePage(ref.key, ref.rawLabel, site, ref)
        assertFalse(page.isUnsupported)
        assertEquals(listOf("最新", "电影"), page.tabs.map { it.label })
        assertEquals("cms:abc:", page.tabs[0].boards.single().id)
        assertEquals("cms:abc:6", page.tabs[1].boards.single().id)
    }
}
