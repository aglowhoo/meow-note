package com.meownote.app.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meownote.app.data.Prefs
import com.meownote.app.data.SortOrder
import com.meownote.app.ui.ChoiceRow
import com.meownote.app.ui.Divider
import com.meownote.app.ui.LocalMeowColors
import com.meownote.app.ui.MeowTheme
import com.meownote.app.ui.SORT_LABELS
import com.meownote.app.ui.Section
import kotlin.concurrent.thread

/**
 * ウィジェットの設定（並び順と表示するメモ）。ウィジェットを置いたときと、
 * ホーム画面でウィジェットを長押しして「設定」を選んだときに開く
 */
class WidgetConfigActivity : ComponentActivity() {
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // 「完了」を押さずに閉じたら、置こうとしたウィジェットは置かない
        setResult(RESULT_CANCELED)
        widgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        val prefs = WidgetPrefs(this)
        val settings = Prefs(this).load()
        val theme = settings.theme
        setContent {
            val dark = when (theme) {
                "1" -> false
                "2" -> true
                else -> isSystemInDarkTheme()
            }
            DisposableEffect(dark) {
                val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            MeowTheme(theme, settings.dynamicColor) {
                var sort by remember { mutableStateOf(prefs.sort(widgetId)) }
                var filter by remember { mutableStateOf(prefs.filter(widgetId)) }
                WidgetConfigScreen(
                    sort = sort,
                    filter = filter,
                    onSort = { sort = it },
                    onFilter = { filter = it },
                    onDone = { done(sort, filter) },
                )
            }
        }
    }

    private fun done(sort: SortOrder, filter: WidgetFilter) {
        WidgetPrefs(this).save(widgetId, sort, filter)
        val app = applicationContext
        val id = widgetId
        thread { NoteListWidget.render(app, AppWidgetManager.getInstance(app), id) }
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        finish()
    }
}

@androidx.compose.runtime.Composable
private fun WidgetConfigScreen(
    sort: SortOrder,
    filter: WidgetFilter,
    onSort: (SortOrder) -> Unit,
    onFilter: (WidgetFilter) -> Unit,
    onDone: () -> Unit,
) {
    val c = LocalMeowColors.current
    Column(
        Modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("ウィジェットの設定", color = c.text, fontSize = 18.sp)
        }
        Column(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 12.dp)) {
            Section("メモの一覧") {
                ChoiceRow(
                    title = "並び順",
                    options = SORT_LABELS,
                    selected = sort.ordinal,
                    onSelect = { onSort(SortOrder.entries[it]) },
                )
                Divider()
                ChoiceRow(
                    title = "表示するメモ",
                    options = WidgetFilter.entries.map { it.label },
                    selected = filter.ordinal,
                    onSelect = { onFilter(WidgetFilter.entries[it]) },
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "あとから変えるときは、ホーム画面でウィジェットを長押しして設定を開きます",
                color = c.textSub,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
        Button(
            onClick = onDone,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(48.dp),
        ) {
            Text("完了", fontSize = 15.sp)
        }
    }
}
