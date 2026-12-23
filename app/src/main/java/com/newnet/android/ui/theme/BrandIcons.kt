package com.newnet.android.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Custom outline and filled brand symbols for Last.fm and ListenBrainz (MetaBrainz).
 * Rendered inside the Now Playing card: outlined while pending, filled once scrobbled.
 */
object BrandIcons {

    val LastFmAccent = Color(0xFFD51007)
    val ListenBrainzAccent = Color(0xFFEB743B)

    /**
     * Last.fm stylized "as" scrobble mark — outlined badge.
     */
    val LastFmOutlined: ImageVector by lazy {
        ImageVector.Builder(
            name = "LastFmOutlined",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 4f)
                lineTo(20f, 4f)
                curveTo(21.1f, 4f, 22f, 4.9f, 22f, 6f)
                lineTo(22f, 18f)
                curveTo(22f, 19.1f, 21.1f, 20f, 20f, 20f)
                lineTo(4f, 20f)
                curveTo(2.9f, 20f, 2f, 19.1f, 2f, 18f)
                lineTo(2f, 6f)
                curveTo(2f, 4.9f, 2.9f, 4f, 4f, 4f)
                close()
            }
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Stylized Last.fm 'a-s' waveform mark
                moveTo(10.6f, 14.2f)
                curveTo(9.9f, 15.1f, 8.9f, 15.5f, 7.8f, 15.5f)
                curveTo(5.9f, 15.5f, 4.5f, 14.0f, 4.5f, 12.0f)
                curveTo(4.5f, 10.0f, 5.9f, 8.5f, 7.8f, 8.5f)
                curveTo(9.6f, 8.5f, 10.6f, 9.7f, 11.4f, 11.5f)
                lineTo(12.3f, 13.6f)
                curveTo(12.9f, 14.9f, 13.9f, 15.5f, 15.3f, 15.5f)
                curveTo(17.1f, 15.5f, 18.4f, 14.6f, 18.4f, 13.3f)
                curveTo(18.4f, 12.1f, 17.5f, 11.6f, 15.9f, 11.3f)
                lineTo(14.8f, 11.0f)
                curveTo(13.6f, 10.7f, 13.1f, 10.3f, 13.1f, 9.6f)
                curveTo(13.1f, 8.8f, 14.0f, 8.3f, 15.3f, 8.3f)
                curveTo(16.4f, 8.3f, 17.3f, 8.7f, 17.8f, 9.3f)
            }
        }.build()
    }

    /**
     * Last.fm stylized "as" scrobble mark — filled badge.
     */
    val LastFmFilled: ImageVector by lazy {
        ImageVector.Builder(
            name = "LastFmFilled",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = SolidColor(Color.Black),
                pathFillType = PathFillType.NonZero,
            ) {
                moveTo(4f, 3.5f)
                lineTo(20f, 3.5f)
                curveTo(21.4f, 3.5f, 22.5f, 4.6f, 22.5f, 6f)
                lineTo(22.5f, 18f)
                curveTo(22.5f, 19.4f, 21.4f, 20.5f, 20f, 20.5f)
                lineTo(4f, 20.5f)
                curveTo(2.6f, 20.5f, 1.5f, 19.4f, 1.5f, 18f)
                lineTo(1.5f, 6f)
                curveTo(1.5f, 4.6f, 2.6f, 3.5f, 4f, 3.5f)
                close()
            }
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(10.6f, 14.2f)
                curveTo(9.9f, 15.1f, 8.9f, 15.5f, 7.8f, 15.5f)
                curveTo(5.9f, 15.5f, 4.5f, 14.0f, 4.5f, 12.0f)
                curveTo(4.5f, 10.0f, 5.9f, 8.5f, 7.8f, 8.5f)
                curveTo(9.6f, 8.5f, 10.6f, 9.7f, 11.4f, 11.5f)
                lineTo(12.3f, 13.6f)
                curveTo(12.9f, 14.9f, 13.9f, 15.5f, 15.3f, 15.5f)
                curveTo(17.1f, 15.5f, 18.4f, 14.6f, 18.4f, 13.3f)
                curveTo(18.4f, 12.1f, 17.5f, 11.6f, 15.9f, 11.3f)
                lineTo(14.8f, 11.0f)
                curveTo(13.6f, 10.7f, 13.1f, 10.3f, 13.1f, 9.6f)
                curveTo(13.1f, 8.8f, 14.0f, 8.3f, 15.3f, 8.3f)
                curveTo(16.4f, 8.3f, 17.3f, 8.7f, 17.8f, 9.3f)
            }
        }.build()
    }

    /**
     * ListenBrainz (MetaBrainz) dual-half hexagon mark — outlined.
     */
    val ListenBrainzOutlined: ImageVector by lazy {
        ImageVector.Builder(
            name = "ListenBrainzOutlined",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            // Left half hexagon (MetaBrainz purple half)
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.6f,
                strokeLineJoin = StrokeJoin.Round,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(11.3f, 2.6f)
                lineTo(3.5f, 7.1f)
                lineTo(3.5f, 16.9f)
                lineTo(11.3f, 21.4f)
                close()
            }
            // Right half hexagon (ListenBrainz orange half)
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.6f,
                strokeLineJoin = StrokeJoin.Round,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(12.7f, 2.6f)
                lineTo(20.5f, 7.1f)
                lineTo(20.5f, 16.9f)
                lineTo(12.7f, 21.4f)
                close()
            }
        }.build()
    }

    /**
     * ListenBrainz (MetaBrainz) dual-half hexagon mark — filled.
     */
    val ListenBrainzFilled: ImageVector by lazy {
        ImageVector.Builder(
            name = "ListenBrainzFilled",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = SolidColor(Color(0xFF353070)),
                pathFillType = PathFillType.NonZero,
            ) {
                moveTo(11.4f, 2.0f)
                lineTo(3.0f, 6.85f)
                lineTo(3.0f, 17.15f)
                lineTo(11.4f, 22.0f)
                close()
            }
            path(
                fill = SolidColor(Color(0xFFEB743B)),
                pathFillType = PathFillType.NonZero,
            ) {
                moveTo(12.6f, 2.0f)
                lineTo(21.0f, 6.85f)
                lineTo(21.0f, 17.15f)
                lineTo(12.6f, 22.0f)
                close()
            }
        }.build()
    }
}
