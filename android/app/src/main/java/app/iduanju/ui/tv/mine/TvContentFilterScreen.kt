package app.iduanju.ui.tv.mine

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import app.iduanju.IdjApp
import app.iduanju.core.util.ContentFilter
import app.iduanju.ui.theme.IdjThemeColors
import app.iduanju.ui.tv.TvRoutes
import app.iduanju.ui.tv.components.LocalTvOverlayHost
import app.iduanju.ui.tv.components.TvListGroup
import app.iduanju.ui.tv.components.TvListRow
import app.iduanju.ui.tv.components.TvTextEntrySpec
import app.iduanju.ui.tv.components.openTextEntry
import app.iduanju.ui.tv.focus.LocalTvToast
import app.iduanju.ui.tv.focus.TvPage
import app.iduanju.ui.tv.focus.TvPageShell
import app.iduanju.ui.tv.theme.TvDimens

/** 三组内容过滤词表。单行输入用逗号分隔，保存前再交给 [ContentFilter.parse]。 */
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
                    FilterRow("filter:cjk", "未成年相关 · 中文", store.cjk) {
                        store.save(it, store.latin, store.nonConsent)
                        toast.show("已保存")
                    }
                    FilterRow("filter:latin", "未成年相关 · 拉丁字母", store.latin) {
                        store.save(store.cjk, it, store.nonConsent)
                        toast.show("已保存")
                    }
                    FilterRow("filter:nonconsent", "非自愿题材", store.nonConsent) {
                        store.save(store.cjk, store.latin, it)
                        toast.show("已保存")
                    }
                    TvListRow("filter:reset", "恢复默认", {
                        host.confirm("恢复默认词表？", "当前三组词会被随包默认值覆盖。", "恢复默认") {
                            store.resetToDefaults()
                            toast.show("已恢复默认词表")
                        }
                    }, isDanger = true)
                }
            }
        }
    }
}

@Composable
private fun FilterRow(key: String, title: String, words: List<String>, onSave: (List<String>) -> Unit) {
    val host = LocalTvOverlayHost.current
    val subtitle = if (words.isEmpty()) "该组当前不过滤" else "${words.size} 词"
    TvListRow(key, title, {
        openTextEntry(host, TvTextEntrySpec(title, value = ContentFilter.encode(words).replace('\n', ','), placeholder = "词与词之间用逗号分隔") { text ->
            onSave(ContentFilter.parse(text.replace(',', '\n')))
        })
    }, subtitle = subtitle)
}
