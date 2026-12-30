package dev.classycam

import android.content.Context
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.util.UUID

class MemoryStoreTest {
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun uri(id: Int) = Uri.parse("content://media/external/images/media/$id")
    private fun store(block: (MemoryStore, () -> MemoryStore) -> Unit) {
        val name = "memory-test-${UUID.randomUUID()}"
        try {
            val reopen = { MemoryStore(context, name) }
            block(reopen(), reopen)
        } finally {
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    @Test fun capturesStayInTheirOriginalRollAcrossRestarts() = store { library, reopen ->
        val summer = library.createRoll("Summer")
        val base = Settings(preset = 4, stamp = false, glow = .3f)
        library.record(uri(1), base)
        val travel = library.createRoll("Travel")
        library.record(uri(2), base.copy(preset = 2))
        library.record(uri(3), base, rollId = summer.id) // explicit snapshot from delayed shutter
        val saved = reopen()
        assertEquals(travel.id, saved.activeRoll?.id)
        assertEquals(listOf(uri(3), uri(1)).toSet(), saved.members(summer.id).map { it.uri }.toSet())
        assertEquals(listOf(uri(2)), saved.members(travel.id).map { it.uri })
        assertEquals(base, saved.assets.first { it.uri == uri(1) }.settings)
    }

    @Test fun addingAndRemovingRollMembershipNeverDeletesTheCapture() = store { library, reopen ->
        val original = library.createRoll("Original")
        library.record(uri(1), Settings(), capturedAt = 1L)
        val second = library.createRoll("Second")
        library.addToRoll(second.id, uri(1))
        library.addToRoll(second.id, uri(1))
        assertEquals(1, library.members(second.id).size)
        library.setCover(original.id, uri(1))
        library.removeFromRoll(original.id, uri(1))
        assertNull(library.coverFor(original.id))
        library.deleteRoll(second.id)
        val saved = reopen()
        assertEquals(listOf(uri(1)), saved.assets.map { it.uri })
        assertNull(saved.activeRoll)
        assertTrue(saved.members(original.id).isEmpty())
    }

    @Test fun rollCoverFallsBackToLatestWhenRemoved() = store { library, _ ->
        val roll = library.createRoll("Here")
        library.record(uri(1), Settings(), capturedAt = 1L)
        library.record(uri(2), Settings(), capturedAt = 2L)
        assertEquals(uri(2), library.coverFor(roll.id)?.uri)
        library.setCover(roll.id, uri(1))
        assertEquals(uri(1), library.coverFor(roll.id)?.uri)
        library.removeFromRoll(roll.id, uri(1))
        assertEquals(uri(2), library.coverFor(roll.id)?.uri)
    }

    @Test fun customCameraSnapshotsSurviveUpdatesAndDeletion() = store { library, reopen ->
        val recipe = Settings(preset = 3, glow = .22f, noise = false, stamp = false,
            order = DateOrder.DMY, date = LocalDate.of(2023, 8, 24), levels = mapOf(3 to .61f), manualZoom = 2.5f)
        val camera = library.saveCamera("Cloudy Sundays", recipe)
        library.record(uri(1), camera.settings)
        library.saveCamera("Rainy Sunday", recipe.copy(glow = .8f), camera.id)
        val saved = reopen()
        assertEquals("Rainy Sunday", saved.activeCamera?.name)
        assertEquals(.8f, checkNotNull(saved.activeCamera).settings.glow, 0f)
        assertEquals(recipe, saved.assets.single().settings)
        assertEquals("Cloudy Sundays", saved.assets.single().cameraName)
        saved.deleteCamera(camera.id)
        val final = reopen()
        assertNull(final.activeCamera)
        assertEquals(recipe, final.assets.single().settings)
    }

    @Test fun motionAndDuplicateCompletionRemainOneMemory() = store { library, reopen ->
        val roll = library.createRoll("A night")
        val still = uri(1)
        val motion = Uri.parse("content://media/external/video/media/9")
        library.record(still, Settings(), capturedAt = 1L)
        library.attachMotion(still, motion)
        library.record(still, Settings(preset = 0), capturedAt = 5L)
        val saved = reopen()
        assertEquals(1, saved.assets.size)
        assertEquals(1, saved.members(roll.id).size)
        assertEquals(motion, saved.assets.single().motionUri)
        assertEquals(1L, saved.assets.single().capturedAt)
        assertEquals(Settings(), saved.assets.single().settings)
    }
}
