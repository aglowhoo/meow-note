package com.meownote.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * アイコンライブラリを入れずに済むよう、使う分だけ自前で持つ。
 * line は Meow シリーズ共通の線の形、icon は Material アイコンの塗りの形
 */
object MeowIcons {
    private fun icon(name: String, path: String) = ImageVector.Builder(
        name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
    ).addPath(pathData = addPathNodes(path), fill = SolidColor(Color.Black)).build()

    /** 24×24、線の太さ 2、端と角は丸 */
    private fun line(name: String, vararg paths: String): ImageVector {
        val builder = ImageVector.Builder(
            name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
        )
        for (path in paths) {
            builder.addPath(
                pathData = addPathNodes(path), stroke = SolidColor(Color.Black), strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            )
        }
        return builder.build()
    }

    private fun circle(cx: Float, cy: Float, r: Float) =
        "M${cx - r} ${cy}a$r $r 0 1 0 ${r * 2} 0a$r $r 0 1 0 ${-r * 2} 0"

    val Settings = line("settings", "M4 8h9M17 8h3M4 16h3M11 16h9", circle(15f, 8f, 2.2f), circle(9f, 16f, 2.2f))
    val Menu = icon("menu", "M3,6h18v2H3zM3,11h18v2H3zM3,16h18v2H3z")
    val Add = line("add", "M12 5v14M5 12h14")
    val Mic = line("mic", "M12 3a3 3 0 0 1 3 3v6a3 3 0 0 1-6 0V6a3 3 0 0 1 3-3z", "M5 11a7 7 0 0 0 14 0M12 18v3")
    val More = icon(
        "more",
        "M12,8c1.1,0 2,-0.9 2,-2s-0.9,-2 -2,-2 -2,0.9 -2,2 0.9,2 2,2zM12,10c-1.1,0 -2,0.9 -2,2s0.9,2 2,2 2,-0.9 2,-2 " +
            "-0.9,-2 -2,-2zM12,16c-1.1,0 -2,0.9 -2,2s0.9,2 2,2 2,-0.9 2,-2 -0.9,-2 -2,-2z",
    )
    val Search = line("search", circle(11f, 11f, 6.5f), "M16 16l4 4")
    val Close = line("close", "M6 6l12 12M18 6L6 18")
    val Check = icon("check", "M9,16.17L4.83,12l-1.42,1.41L9,19 21,7l-1.41,-1.41z")
    val Chevron = line("chevron", "M9 5l7 7-7 7")
    val Back = line("back", "M15 5l-7 7 7 7")
    val Share = icon(
        "share",
        "M18,16.08c-0.76,0 -1.44,0.3 -1.96,0.77L8.91,12.7c0.05,-0.23 0.09,-0.46 0.09,-0.7s-0.04,-0.47 -0.09,-0.7l7.05,-4.11" +
            "c0.54,0.5 1.25,0.81 2.04,0.81 1.66,0 3,-1.34 3,-3s-1.34,-3 -3,-3 -3,1.34 -3,3c0,0.24 0.04,0.47 0.09,0.7L8.04,9.81" +
            "C7.5,9.31 6.79,9 6,9c-1.66,0 -3,1.34 -3,3s1.34,3 3,3c0.79,0 1.5,-0.31 2.04,-0.81l7.12,4.16c-0.05,0.21 -0.08,0.43 " +
            "-0.08,0.65 0,1.61 1.31,2.92 2.92,2.92 1.61,0 2.92,-1.31 2.92,-2.92s-1.31,-2.92 -2.92,-2.92z",
    )
    val Pin = icon(
        "pin",
        "M16,9V4h1c0.55,0 1,-0.45 1,-1s-0.45,-1 -1,-1H7C6.45,2 6,2.45 6,3s0.45,1 1,1h1v5c0,1.66 -1.34,3 -3,3v2h5.97v7l1,1 1,-1v-7" +
            "H19v-2c-1.66,0 -3,-1.34 -3,-3z",
    )
    val PinOutline = icon(
        "pin_outline",
        "M14,4v5c0,1.12 0.37,2.16 1,3H9c0.65,-0.86 1,-1.9 1,-3V4h4M17,2H7C6.45,2 6,2.45 6,3s0.45,1 1,1h1v5c0,1.66 -1.34,3 -3,3v2" +
            "h5.97v7l1,1 1,-1v-7H19v-2c-1.66,0 -3,-1.34 -3,-3V4h1c0.55,0 1,-0.45 1,-1s-0.45,-1 -1,-1z",
    )
    val Download = icon(
        "download",
        "M19,12v7H5v-7H3v7c0,1.1 0.9,2 2,2h14c1.1,0 2,-0.9 2,-2v-7h-2zM13,12.67l2.59,-2.58L17,11.5l-5,5 -5,-5 1.41,-1.41L11,12.67V3h2z",
    )
    val Clock = icon(
        "clock",
        "M11.99,2C6.47,2 2,6.48 2,12s4.47,10 9.99,10C17.52,22 22,17.52 22,12S17.52,2 11.99,2zM12,20c-4.42,0 -8,-3.58 -8,-8" +
            "s3.58,-8 8,-8 8,3.58 8,8 -3.58,8 -8,8zM12.5,7H11v6l5.25,3.15 0.75,-1.23 -4.5,-2.67z",
    )
    val Delete = line("delete", "M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13")

    /** 設定画面のいちばん下の猫。アプリのアイコン（ic_launcher_foreground.xml）から地の丸を除いた絵 */
    fun cat(body: Color): ImageVector = ImageVector.Builder(
        name = "cat", defaultWidth = 34.dp, defaultHeight = 38.dp, viewportWidth = 56f, viewportHeight = 62f,
    ).addGroup(translationX = -26f, translationY = -22f)
        .addPath(
            pathData = addPathNodes(
                "M34,44L38,26L51,38ZM57,38L70,26L74,44ZM38,37H70A8,8 0,0 1,78 45V72A8,8 0,0 1,70 80H38A8,8 0,0 1,30 72V45A8,8 0,0 1,38 37Z",
            ),
            fill = SolidColor(body),
        )
        .addPath(
            pathData = addPathNodes(
                "M40.6,55a3.4,3.4 0,1 0,6.8 0a3.4,3.4 0,1 0,-6.8 0ZM60.6,55a3.4,3.4 0,1 0,6.8 0a3.4,3.4 0,1 0,-6.8 0Z",
            ),
            fill = SolidColor(Color.White),
        )
        .addPath(
            pathData = addPathNodes("M50,61q2,3.4 4,0q2,3.4 4,0"),
            stroke = SolidColor(Color.White), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round,
        )
        .addPath(
            pathData = addPathNodes("M33,59.5L40,60.5M33.5,64.5L40,63.5M75,59.5L68,60.5M74.5,64.5L68,63.5"),
            stroke = SolidColor(Color.White), strokeAlpha = 0.55f, strokeLineWidth = 1.4f, strokeLineCap = StrokeCap.Round,
        )
        .clearGroup()
        .build()
}

/**
 * 目印の絞り込みボタンの猫の顔。filled = 絞り込み中
 */
@Composable
fun CatFace(color: Color, filled: Boolean, size: Dp = 24.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            // 左耳 → 頭のてっぺん → 右耳 → 頬 → あご
            moveTo(w * 0.14f, h * 0.18f)
            lineTo(w * 0.38f, h * 0.34f)
            quadraticTo(w * 0.5f, h * 0.30f, w * 0.62f, h * 0.34f)
            lineTo(w * 0.86f, h * 0.18f)
            lineTo(w * 0.86f, h * 0.56f)
            quadraticTo(w * 0.86f, h * 0.86f, w * 0.5f, h * 0.86f)
            quadraticTo(w * 0.14f, h * 0.86f, w * 0.14f, h * 0.56f)
            close()
        }
        if (filled) {
            drawPath(path, color)
            val eye = if (filled) Color.White.copy(alpha = 0.9f) else color
            drawCircle(eye, radius = w * 0.045f, center = Offset(w * 0.38f, h * 0.58f))
            drawCircle(eye, radius = w * 0.045f, center = Offset(w * 0.62f, h * 0.58f))
        } else {
            drawPath(path, color, style = Stroke(width = w * 0.075f))
            drawCircle(color, radius = w * 0.045f, center = Offset(w * 0.38f, h * 0.58f))
            drawCircle(color, radius = w * 0.045f, center = Offset(w * 0.62f, h * 0.58f))
        }
    }
}
