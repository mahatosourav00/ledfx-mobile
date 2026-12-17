package org.ledfxmobile.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.ledfxmobile.app.effects.Effects

class EffectStepTest {
    private val first = Effects.all.first().id
    private val last = Effects.all.last().id

    @Test fun stepWrapsAround() {
        assertEquals(last, Effects.step(first, -1))
        assertEquals(first, Effects.step(last, 1))
        assertEquals(Effects.all[1].id, Effects.step(first, 1))
    }

    @Test fun unknownEffectStartsFromTheFirst() {
        assertEquals(Effects.all[1].id, Effects.step("does-not-exist", 1))
    }

    @Test fun randomIsDifferentAndValid() {
        repeat(50) {
            val id = Effects.random(first)
            assertNotEquals(first, id)
            assert(Effects.exists(id))
        }
    }
}

class PresetActiveTest {
    private val preset = org.ledfxmobile.app.effects.Preset(
        "user:1", "Mine", "energy", mapOf("blur" to 2.0), listOf(0xFF0000, 0x0000FF),
    )

    @Test fun appliedPresetIsActive() {
        val s = preset.applyTo(org.ledfxmobile.app.model.EffectSettings())
        assert(preset.isActive(s))
    }

    @Test fun changedSettingOrOtherEffectIsNotActive() {
        val s = preset.applyTo(org.ledfxmobile.app.model.EffectSettings())
        assert(!preset.isActive(s.withValue("blur", 3.0)))
        assert(!preset.isActive(s.copy(effectId = "wavelength")))
    }
}
