package dev.classycam

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// The picker and the JPEG renderer share the same cell bounds in output pixels.
internal data class BoothCell(val x: Int, val y: Int, val width: Int, val height: Int)

internal enum class BoothLayout(
    val title: String, val width: Int, val height: Int, val cells: List<BoothCell>
) {
    GRID("Grid", 1440, 2160, List(4) { BoothCell(it % 2 * 720, it / 2 * 1080, 720, 1080) }),
    STRIP("Strip", 864, 2880, List(4) { BoothCell(0, it * 720, 864, 720) }),
    FEATURE("Feature", 1620, 2160, listOf(BoothCell(0, 0, 1620, 1440)) +
        List(3) { BoothCell(it * 540, 1440, 540, 720) }),
    PAIR("Pair", 2160, 1440, List(2) { BoothCell(it * 1080, 0, 1080, 1440) }),
    STACK("Stack", 1440, 2160, List(2) { BoothCell(0, it * 1080, 1440, 1080) }),
    TRIO("Trio", 1800, 1800, listOf(
        BoothCell(0, 0, 1080, 1800), BoothCell(1080, 0, 720, 900), BoothCell(1080, 900, 720, 900)
    )),
    TRIPTYCH("Triptych", 2160, 1080, List(3) { BoothCell(it * 720, 0, 720, 1080) }),
    FILM("Film", 960, 2880, List(3) { BoothCell(0, it * 960, 960, 960) }),
    COVER("Cover", 1440, 2160, listOf(
        BoothCell(0, 0, 1440, 1320), BoothCell(0, 1320, 720, 840), BoothCell(720, 1320, 720, 840)
    )),
    OFFSET("Offset", 1440, 1920, listOf(
        BoothCell(0, 0, 720, 1200), BoothCell(720, 0, 720, 720),
        BoothCell(0, 1200, 720, 720), BoothCell(720, 720, 720, 1200)
    )),
    SIDEBAR("Sidebar", 1920, 1800, listOf(BoothCell(0, 0, 1320, 1800)) +
        List(3) { BoothCell(1320, it * 600, 600, 600) }),
    MOSAIC("Mosaic", 1800, 1800, listOf(
        BoothCell(0, 0, 1200, 1200), BoothCell(1200, 0, 600, 600), BoothCell(1200, 600, 600, 600)
    ) + List(3) { BoothCell(it * 600, 1200, 600, 600) }),
    CENTER("Center", 2160, 1440, listOf(
        BoothCell(540, 0, 1080, 1440), BoothCell(0, 0, 540, 720), BoothCell(1620, 0, 540, 720),
        BoothCell(0, 720, 540, 720), BoothCell(1620, 720, 540, 720)
    )),
    SIX("Six-up", 1440, 2160, List(6) { BoothCell(it % 2 * 720, it / 2 * 720, 720, 720) }),
    NINE("Nine-up", 1800, 1800, List(9) { BoothCell(it % 3 * 600, it / 3 * 600, 600, 600) })
}

@Composable
internal fun BoothLayouts(selected: BoothLayout, choose: (BoothLayout) -> Unit) {
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BoothLayout.entries.chunked(3).forEach { layouts ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                layouts.forEach { layout ->
                    val active = selected == layout
                    val tint = if (active) ink else paper
                    Column(
                        Modifier.weight(1f)
                            .background(if (active) ember else ink, RoundedCornerShape(10.dp))
                            .selectable(active, role = Role.RadioButton) { choose(layout) }
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Canvas(Modifier.size(38.dp)) {
                            val scale = size.minDimension / maxOf(layout.width, layout.height)
                            val origin = center - Offset(layout.width * scale / 2, layout.height * scale / 2)
                            for (cell in layout.cells) {
                                drawRect(tint, origin + Offset(cell.x * scale + 1, cell.y * scale + 1),
                                    Size(cell.width * scale - 2, cell.height * scale - 2))
                            }
                        }
                        Text("${layout.title} · ${layout.cells.size}", color = tint, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
