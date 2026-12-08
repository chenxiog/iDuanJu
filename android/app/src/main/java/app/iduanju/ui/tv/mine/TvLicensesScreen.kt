package app.iduanju.ui.tv.mine

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import app.iduanju.ui.profile.appLicenses
import app.iduanju.ui.theme.IdjThemeColors
import app.iduanju.ui.tv.TvRoutes
import app.iduanju.ui.tv.components.TvListGroup
import app.iduanju.ui.tv.components.TvListRow
import app.iduanju.ui.tv.focus.TvPage
import app.iduanju.ui.tv.focus.TvPageShell
import app.iduanju.ui.tv.theme.TvDimens

/** 开源许可列表，条目与触屏页相同。 */
@Composable
fun TvLicensesScreen() {
    val items = appLicenses()
    TvPage(routeKey = TvRoutes.LICENSES, initialFocus = { "license:0" }) {
        TvPageShell {
            Column(verticalArrangement = Arrangement.spacedBy(TvDimens.spaceLg)) {
                Text("开源许可", color = IdjThemeColors.text, fontSize = TvDimens.textDisplay, fontWeight = FontWeight.ExtraBold)
                TvListGroup {
                    items.forEachIndexed { index, entry ->
                        val subtitle = listOfNotNull(entry.license, entry.note).joinToString(" · ")
                        TvListRow("license:$index", entry.name, {}, subtitle = subtitle.ifEmpty { null }, trailing = null)
                    }
                }
            }
        }
    }
}
