package com.g1.booklog.ui.theme

import com.g1.booklog.data.model.ReadingStatus
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** 24칸 그림을 같은 굵기의 선으로 그린다. fill은 안쪽을 채우는 진하기다 */
private fun lineIcon(path: String, fill: Float = 0f, stroke: Float = 1.7f): Lazy<ImageVector> = lazy {
    ImageVector.Builder("BookIcon", 24.dp, 24.dp, 24f, 24f).addPath(
        pathData = addPathNodes(path),
        fill = if (fill > 0f) SolidColor(Color.Black) else null,
        fillAlpha = fill,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = stroke,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round
    ).build()
}

private const val HOME = "M12 3l9 7v10h-6v-5H9v5H3V10z"
private const val SHELF = "M5 4h4v16H5z M9 4h4v16H9z M13.500 5l4-1 3 15-4 1z"
private const val OPEN_BOOK = "M12 5C9.5 4 5 4 3 5v14c2-.5 6.500-.5 9 0c2.500-.5 7-.5 9 0V5c-2-1-6.500-1-9 0z M12 5v14"
private const val CLOSED_BOOK = "M19 4v16H7a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z M19 16H7a2 2 0 0 0-2 2"
private const val CALENDAR = "M6 5h12a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z M16 3v4 M8 3v4 M4 11h16"
private const val STATS = "M4 20h16 M6 16v-4 M10 16V8 M14 16v-6 M18 16V5"
private const val NOTE = "M6 4h12v17H6z M9 9h6 M9 13h6 M9 17h4 M9 2.500v3 M15 2.500v3"
private const val STAR = "M12 17.500l-6.200 3.300 1.200-6.900-5-4.900 6.900-1L12 1.800l3.100 6.200 6.900 1-5 4.900 1.200 6.900z"

/** 앱에서 쓰는 아이콘. 일부 모양은 Tabler Icons(MIT)를 따랐다 */
object BookIcons {
    val Home by lineIcon(HOME)
    val HomeOn by lineIcon(HOME, fill = 0.2f, stroke = 2f)
    val Library by lineIcon(SHELF)
    val LibraryOn by lineIcon(SHELF, fill = 0.2f, stroke = 2f)

    // 독서 상태: 덮인 책, 펼친 책, 체크한 책
    val Book by lineIcon(CLOSED_BOOK)
    val OpenBook by lineIcon(OPEN_BOOK)
    val BookDone by lineIcon("$CLOSED_BOOK M9 10l2 2 4-4")

    val Calendar by lineIcon(CALENDAR)
    val CalendarOn by lineIcon(CALENDAR, fill = 0.2f, stroke = 2f)
    val Stats by lineIcon(STATS)
    val StatsOn by lineIcon(STATS, stroke = 2.4f)
    val Note by lineIcon(NOTE)
    val NoteOn by lineIcon(NOTE, fill = 0.2f, stroke = 2f)

    val Star by lineIcon(STAR, fill = 1f)
    val StarOutline by lineIcon(STAR)

    val Back by lineIcon("M5 12h14 M5 12l6 6 M5 12l6-6")
    val Left by lineIcon("M15 6l-6 6 6 6")
    val Right by lineIcon("M9 6l6 6-6 6")
    val Add by lineIcon("M12 5v14 M5 12h14")
    val Remove by lineIcon("M5 12h14")
    val Check by lineIcon("M5 12l5 5L20 7")
    val Close by lineIcon("M18 6L6 18 M6 6l12 12")
    val Search by lineIcon("M10 3a7 7 0 1 0 0 14a7 7 0 1 0 0-14z M21 21l-6-6")
    val Sort by lineIcon("M4 6h16 M4 12h11 M4 18h6")
    val Drag by lineIcon("M4 9h16 M4 15h16", stroke = 2f)
    val Edit by lineIcon("M4 20h4L18.500 9.500a2.800 2.800 0 0 0-4-4L4 16z M13.500 6.500l4 4")
    val Undo by lineIcon("M9 14l-4-4 4-4 M5 10h11a4 4 0 1 1 0 8h-1")
    val Rotate by lineIcon("M19.950 11a8 8 0 1 0-.5 4 M19.950 20v-5h-5")
    val CheckCircle by lineIcon("M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18z M9 12l2 2 4-4")
    val Camera by lineIcon("M5 7h1a2 2 0 0 0 2-2a1 1 0 0 1 1-1h6a1 1 0 0 1 1 1a2 2 0 0 0 2 2h1a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V9a2 2 0 0 1 2-2 M12 10a3 3 0 1 0 0 6a3 3 0 1 0 0-6z")
    val Photo by lineIcon("M15 8h.01 M6 3h12a3 3 0 0 1 3 3v12a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3V6a3 3 0 0 1 3-3z M3 16l5-5c.93-.9 2.070-.9 3 0l5 5 M14 14l1-1c.93-.9 2.070-.9 3 0l3 3")
    val Flash by lineIcon("M13 3v7h6l-8 11v-7H5z", fill = 0.2f)
    val FlashOff by lineIcon("M3 3l18 18 M15.200 15.200L11 21v-7H5l3.800-5.200 M10.500 6.500L13 3v6 M14 10h5l-2.100 2.900")
    val Moon by lineIcon("M12 3a7.500 7.500 0 0 0 7.900 12.400A9 9 0 1 1 12 3z")
    val Sun by lineIcon("M12 8a4 4 0 1 0 0 8a4 4 0 1 0 0-8z M3 12h1 M12 3v1 M20 12h1 M12 20v1 M5.600 5.600l.7.7 M18.400 5.600l-.7.7 M17.700 17.700l.7.7 M6.300 17.700l-.7.7")
    val Person by lineIcon("M12 3a4 4 0 1 0 0 8a4 4 0 1 0 0-8z M6 21v-2a4 4 0 0 1 4-4h4a4 4 0 0 1 4 4v2")
    val Friends by lineIcon("M9 3a4 4 0 1 0 0 8a4 4 0 1 0 0-8z M3 21v-2a4 4 0 0 1 4-4h4a4 4 0 0 1 4 4v2 M16 3.130a4 4 0 0 1 0 7.750 M21 21v-2a4 4 0 0 0-3-3.850")
    val CloudUp by lineIcon("M7 18a4.600 4.400 0 0 1 0-9a5 4.500 0 0 1 11 2h1a3.500 3.500 0 0 1 0 7h-1 M9 15l3-3 3 3 M12 12v9")
    val CloudDown by lineIcon("M19 18a3.500 3.500 0 0 0 0-7h-1a5 4.500 0 0 0-11-2a4.600 4.400 0 0 0-2.100 8.400 M12 13v9 M9 19l3 3 3-3")
    val Crown by lineIcon("M12 6l4 6 5-4-2 10H5L3 8l5 4z", fill = 0.2f)

    val StarHalf: ImageVector by lazy {
        ImageVector.Builder("StarHalf", 24.dp, 24.dp, 24f, 24f)
            .addPath(addPathNodes("M12 17.500l-6.200 3.300 1.200-6.900-5-4.900 6.900-1L12 1.800z"), fill = SolidColor(Color.Black))
            .addPath(addPathNodes(STAR), stroke = SolidColor(Color.Black), strokeLineWidth = 1.7f, strokeLineJoin = StrokeJoin.Round)
            .build()
    }
}

val ReadingStatus.icon: ImageVector
    get() = when (this) {
        ReadingStatus.WANT_TO_READ -> BookIcons.Book
        ReadingStatus.READING -> BookIcons.OpenBook
        ReadingStatus.COMPLETED -> BookIcons.BookDone
    }
