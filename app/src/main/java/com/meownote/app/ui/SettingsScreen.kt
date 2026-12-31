package com.meownote.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meownote.app.data.SortOrder

internal val SORT_LABELS = listOf("更新日時の新しい順", "更新日時の古い順", "作成日時の新しい順", "作成日時の古い順")
private val THEME_LABELS = listOf("端末に合わせる", "ライト", "ダーク")
private val PALETTE_LABELS = listOf("ネコミミ", "壁紙に合わせる")
private val TEXT_SIZE_LABELS = listOf("最大", "大", "中", "小", "最小")

/** アプリ設定。バックアップの書き出し・読み込みもここに置く */
@Composable
fun SettingsScreen(vm: MainViewModel, onExport: () -> Unit, onImport: () -> Unit) {
    val c = LocalMeowColors.current
    val s = vm.settings
    val scroll = rememberScrollState()
    var showLicenses by remember { mutableStateOf(false) }
    BackHandler(onBack = vm::closeSettings)
    if (showLicenses) {
        LicensesScreen(onClose = { showLicenses = false })
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(c.background)
            // 下の一覧にタップが通らないようにする
            .clickable(enabled = false) {}
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        ScreenHeader("アプリ設定", vm::closeSettings)

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(horizontal = 12.dp),
        ) {
            Section("表示") {
                ChoiceRow(
                    title = "並び順",
                    options = SORT_LABELS,
                    selected = s.sort.ordinal,
                    onSelect = { i -> vm.updateSettings { it.copy(sort = SortOrder.entries[i]) } },
                )
                Divider()
                ChoiceRow(
                    title = "テーマ",
                    options = THEME_LABELS,
                    selected = s.theme.toIntOrNull()?.coerceIn(0, 2) ?: 0,
                    onSelect = { i -> vm.updateSettings { it.copy(theme = i.toString()) } },
                )
                Divider()
                ChoiceRow(
                    title = "配色",
                    options = PALETTE_LABELS,
                    selected = if (s.dynamicColor) 1 else 0,
                    onSelect = { i -> vm.updateSettings { it.copy(palette = i.toString()) } },
                )
                Divider()
                SwitchRow(
                    title = "一覧で改行を表示する",
                    summary = "オフにすると改行を詰めて表示します",
                    checked = s.useLineBreaks,
                    onChange = { v -> vm.updateSettings { it.copy(useLineBreaks = v) } },
                )
                Divider()
                SwitchRow(
                    title = "表記ゆれ検索",
                    summary = "ひらがなとカタカナを区別せずに検索します",
                    checked = s.orthographicSearch,
                    onChange = { v -> vm.updateSettings { it.copy(orthographicSearch = v) } },
                )
            }

            Section("メモ") {
                ChoiceRow(
                    title = "文字サイズ",
                    options = TEXT_SIZE_LABELS,
                    selected = s.textSize,
                    onSelect = { i -> vm.updateSettings { it.copy(textSize = i) } },
                )
                Divider()
                SwitchRow(
                    title = "新規メモ作成時に目印をつける",
                    checked = s.defaultEar,
                    onChange = { v -> vm.updateSettings { it.copy(defaultEar = v) } },
                )
                Divider()
                SwitchRow(
                    title = "リンクをタップで開く",
                    summary = "メモの中の URL などをタップできるようにします",
                    checked = s.autoLink,
                    onChange = { v -> vm.updateSettings { it.copy(autoLink = v) } },
                )
            }

            Section("確認ダイアログ") {
                SwitchRow(
                    title = "編集",
                    summary = "メモを閉じるときに保存するか確認します",
                    checked = s.confirmSave,
                    onChange = { v -> vm.updateSettings { it.copy(confirmSave = v) } },
                )
                Divider()
                SwitchRow(
                    title = "削除",
                    summary = "メモを削除する前に確認します",
                    checked = s.confirmDelete,
                    onChange = { v -> vm.updateSettings { it.copy(confirmDelete = v) } },
                )
            }

            Section("そのほか") {
                SwitchRow(
                    title = "効果音",
                    checked = s.sound,
                    onChange = { v -> vm.updateSettings { it.copy(sound = v) } },
                )
                Divider()
                ActionRow(title = "ライセンス", summary = "フォントやライブラリのライセンスを表示します", onClick = { showLicenses = true })
            }

            Section("バックアップ") {
                ActionRow(title = "バックアップを書き出し", summary = "すべてのメモを、バックアップ用のファイルにまとめて保存します", onClick = onExport)
                Divider()
                ActionRow(
                    title = "バックアップを読み込み",
                    summary = "保存しておいたバックアップからメモを元に戻します（今のメモは置き換わります）",
                    onClick = onImport,
                )
            }

            Footer()
        }
    }
}

/** 左に戻るボタンのある、画面の見出し */
@Composable
internal fun ScreenHeader(title: String, onBack: () -> Unit) {
    val c = LocalMeowColors.current
    Row(
        Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(MeowIcons.Back, contentDescription = "戻る", tint = c.text)
        }
        Text(title, color = c.text, fontSize = 18.sp, modifier = Modifier.padding(start = 4.dp))
    }
}

@Composable
internal fun Section(title: String, content: @Composable () -> Unit) {
    val c = LocalMeowColors.current
    Text(
        title,
        color = c.accent,
        fontSize = 13.sp,
        modifier = Modifier.padding(start = 8.dp, top = 18.dp, bottom = 8.dp),
    )
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.card)) {
        content()
    }
}

@Composable
internal fun Divider() {
    HorizontalDivider(
        color = LocalMeowColors.current.background,
        thickness = 1.dp,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

@Composable
private fun RowBase(onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) { content() }
}

@Composable
private fun TitleSummary(title: String, summary: String?, modifier: Modifier = Modifier) {
    val c = LocalMeowColors.current
    Column(modifier) {
        Text(title, color = c.text, fontSize = 15.sp)
        if (summary != null) {
            Spacer(Modifier.height(2.dp))
            Text(summary, color = c.textSub, fontSize = 12.sp, lineHeight = 17.sp)
        }
    }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, summary: String? = null) {
    val c = LocalMeowColors.current
    RowBase(onClick = { onChange(!checked) }) {
        TitleSummary(title, summary, Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = c.onAccent,
                checkedTrackColor = c.accent,
                uncheckedThumbColor = c.textSub,
                uncheckedTrackColor = c.background,
                uncheckedBorderColor = c.textSub,
            ),
        )
    }
}

@Composable
internal fun ChoiceRow(title: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val c = LocalMeowColors.current
    var open by remember { mutableStateOf(false) }
    RowBase(onClick = { open = true }) {
        TitleSummary(title, options.getOrNull(selected), Modifier.weight(1f))
        Icon(MeowIcons.Chevron, contentDescription = null, tint = c.textSub, modifier = Modifier.size(20.dp))
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(title) },
            text = {
                Column {
                    options.forEachIndexed { i, label ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelect(i); open = false }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = i == selected,
                                onClick = { onSelect(i); open = false },
                                colors = RadioButtonDefaults.colors(selectedColor = c.accent, unselectedColor = c.textSub),
                            )
                            Text(label, color = c.text, fontSize = 15.sp)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text("キャンセル") } },
        )
    }
}

@Composable
private fun ActionRow(title: String, summary: String?, onClick: () -> Unit) {
    val c = LocalMeowColors.current
    RowBase(onClick = onClick) {
        TitleSummary(title, summary, Modifier.weight(1f))
        Icon(MeowIcons.Chevron, contentDescription = null, tint = c.textSub, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun Footer() {
    val c = LocalMeowColors.current
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: ""
    }
    Box(Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(remember(c.accent) { MeowIcons.cat(c.accent) }, contentDescription = null)
            Spacer(Modifier.height(6.dp))
            Text("MEOW NOTE", color = c.textSub, fontSize = 12.sp, letterSpacing = 3.sp)
            Text("ver $version", color = c.textSub, fontSize = 11.sp)
        }
    }
}
