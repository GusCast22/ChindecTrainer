package com.chindec.trainer.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Small custom icons (material-icons-core has no dumbbell / gauge / chart). */
object AppIcons {
    val Train: ImageVector by lazy {
        icon("train", "M1.5 10h2v4h-2z M4.5 7h3v10h-3z M8.5 11h7v2h-7z M16.5 7h3v10h-3z M20.5 10h2v4h-2z")
    }
    val Live: ImageVector by lazy {
        icon(
            "live",
            "M20.38 8.57l-1.23 1.85a8 8 0 0 1 -0.22 7.58H5.07A8 8 0 0 1 15.58 6.85l1.85 -1.23A10 10 0 0 0 3.35 19" +
                "a2 2 0 0 0 1.72 1h13.85a2 2 0 0 0 1.74 -1a10 10 0 0 0 -0.27 -10.44z" +
                "M10.59 15.41a2 2 0 0 0 2.83 0l5.66 -8.49l-8.49 5.66a2 2 0 0 0 0 2.83z",
        )
    }
    val Progress: ImageVector by lazy {
        icon("progress", "M3.5 18.49l6 -6.01l4 4L22 6.92l-1.41 -1.41l-7.09 7.97l-4 -4L2 16.99z")
    }

    private fun icon(name: String, path: String): ImageVector =
        ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(pathData = addPathNodes(path), fill = SolidColor(Color.Black))
            .build()
}
