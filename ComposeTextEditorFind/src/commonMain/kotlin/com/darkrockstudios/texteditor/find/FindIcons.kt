/*
 * Copyright 2024 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.darkrockstudios.texteditor.find

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * The find bar's icons, copied from Material Icons 1.7.3: the extended artifact is about
 * 37 MB on desktop, and neither it nor the core one is published for native Linux.
 */
internal object FindIcons {
	val ArrowLeft: ImageVector by lazy {
		icon("ArrowLeft", autoMirror = true) {
			moveTo(15.41f, 16.59f)
			lineTo(10.83f, 12.0f)
			lineToRelative(4.58f, -4.59f)
			lineTo(14.0f, 6.0f)
			lineToRelative(-6.0f, 6.0f)
			lineToRelative(6.0f, 6.0f)
			lineToRelative(1.41f, -1.41f)
			close()
		}
	}

	val ArrowRight: ImageVector by lazy {
		icon("ArrowRight", autoMirror = true) {
			moveTo(8.59f, 16.59f)
			lineTo(13.17f, 12.0f)
			lineTo(8.59f, 7.41f)
			lineTo(10.0f, 6.0f)
			lineToRelative(6.0f, 6.0f)
			lineToRelative(-6.0f, 6.0f)
			lineToRelative(-1.41f, -1.41f)
			close()
		}
	}

	val Close: ImageVector by lazy {
		icon("Close") {
			moveTo(19.0f, 6.41f)
			lineTo(17.59f, 5.0f)
			lineTo(12.0f, 10.59f)
			lineTo(6.41f, 5.0f)
			lineTo(5.0f, 6.41f)
			lineTo(10.59f, 12.0f)
			lineTo(5.0f, 17.59f)
			lineTo(6.41f, 19.0f)
			lineTo(12.0f, 13.41f)
			lineTo(17.59f, 19.0f)
			lineTo(19.0f, 17.59f)
			lineTo(13.41f, 12.0f)
			close()
		}
	}

	val Done: ImageVector by lazy {
		icon("Done") {
			moveTo(9.0f, 16.2f)
			lineTo(4.8f, 12.0f)
			lineToRelative(-1.4f, 1.4f)
			lineTo(9.0f, 19.0f)
			lineTo(21.0f, 7.0f)
			lineToRelative(-1.4f, -1.4f)
			lineTo(9.0f, 16.2f)
			close()
		}
	}

	val DoneAll: ImageVector by lazy {
		icon("DoneAll") {
			moveTo(18.0f, 7.0f)
			lineToRelative(-1.41f, -1.41f)
			lineToRelative(-6.34f, 6.34f)
			lineToRelative(1.41f, 1.41f)
			lineTo(18.0f, 7.0f)
			close()
			moveTo(22.24f, 5.59f)
			lineTo(11.66f, 16.17f)
			lineTo(7.48f, 12.0f)
			lineToRelative(-1.41f, 1.41f)
			lineTo(11.66f, 19.0f)
			lineToRelative(12.0f, -12.0f)
			lineToRelative(-1.42f, -1.41f)
			close()
			moveTo(0.41f, 13.41f)
			lineTo(6.0f, 19.0f)
			lineToRelative(1.41f, -1.41f)
			lineTo(1.83f, 12.0f)
			lineTo(0.41f, 13.41f)
			close()
		}
	}

	val FindReplace: ImageVector by lazy {
		icon("FindReplace") {
			moveTo(11.0f, 6.0f)
			curveToRelative(1.38f, 0.0f, 2.63f, 0.56f, 3.54f, 1.46f)
			lineTo(12.0f, 10.0f)
			horizontalLineToRelative(6.0f)
			lineTo(18.0f, 4.0f)
			lineToRelative(-2.05f, 2.05f)
			curveTo(14.68f, 4.78f, 12.93f, 4.0f, 11.0f, 4.0f)
			curveToRelative(-3.53f, 0.0f, -6.43f, 2.61f, -6.92f, 6.0f)
			lineTo(6.1f, 10.0f)
			curveToRelative(0.46f, -2.28f, 2.48f, -4.0f, 4.9f, -4.0f)
			close()
			moveTo(16.64f, 15.14f)
			curveToRelative(0.66f, -0.9f, 1.12f, -1.97f, 1.28f, -3.14f)
			lineTo(15.9f, 12.0f)
			curveToRelative(-0.46f, 2.28f, -2.48f, 4.0f, -4.9f, 4.0f)
			curveToRelative(-1.38f, 0.0f, -2.63f, -0.56f, -3.54f, -1.46f)
			lineTo(10.0f, 12.0f)
			lineTo(4.0f, 12.0f)
			verticalLineToRelative(6.0f)
			lineToRelative(2.05f, -2.05f)
			curveTo(7.32f, 17.22f, 9.07f, 18.0f, 11.0f, 18.0f)
			curveToRelative(1.55f, 0.0f, 2.98f, -0.51f, 4.14f, -1.36f)
			lineTo(20.0f, 21.49f)
			lineTo(21.49f, 20.0f)
			lineToRelative(-4.85f, -4.86f)
			close()
		}
	}
}

private fun icon(name: String, autoMirror: Boolean = false, pathBuilder: PathBuilder.() -> Unit): ImageVector =
	ImageVector.Builder(
		name = name,
		defaultWidth = 24.dp,
		defaultHeight = 24.dp,
		viewportWidth = 24f,
		viewportHeight = 24f,
		autoMirror = autoMirror,
	).path(
		fill = SolidColor(Color.Black),
		pathBuilder = pathBuilder,
	).build()
