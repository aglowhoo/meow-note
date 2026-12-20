package com.meownote.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** アプリに入っているものと、そのライセンス文（assets/licenses）。ライブラリやフォントを足したらここにも足す */
private enum class License(val title: String, val about: String, val file: String) {
    FONT("Gen Interface JP", "フォント。SIL Open Font License 1.1", "GenInterfaceJP-OFL.txt"),
    LIBRARIES(
        "AndroidX・Jetpack Compose・Kotlin・Material アイコンなど",
        "ライブラリとアイコン。Apache License 2.0",
        "Apache-2.0.txt",
    ),
}

/** 設定から開く、ライセンスの画面 */
@Composable
internal fun LicensesScreen(onClose: () -> Unit) {
    val c = LocalMeowColors.current
    val assets = LocalContext.current.assets
    BackHandler(onBack = onClose)

    Column(
        Modifier
            .fillMaxSize()
            .background(c.background)
            // 下の一覧にタップが通らないようにする
            .clickable(enabled = false) {}
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        ScreenHeader("ライセンス", onClose)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
        ) {
            License.entries.forEach { license ->
                val text = remember(license) {
                    assets.open("licenses/${license.file}").bufferedReader().use { it.readText() }.trim('\n')
                }
                Section(license.title) {
                    Column(Modifier.padding(16.dp)) {
                        Text(license.about, color = c.text, fontSize = 13.sp)
                        Spacer(Modifier.height(10.dp))
                        Text(text, color = c.textSub, fontSize = 10.sp, lineHeight = 15.sp)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
