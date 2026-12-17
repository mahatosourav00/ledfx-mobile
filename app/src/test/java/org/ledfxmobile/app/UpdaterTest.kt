package org.ledfxmobile.app

import org.ledfxmobile.app.update.Updater
import org.junit.Test
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

class UpdaterTest {
    @Test fun newerVersionsAreDetected() {
        assertTrue(Updater.isNewer("0.3.2", "0.3.1"))
        assertTrue(Updater.isNewer("v0.4.0", "0.3.9"))
        assertTrue(Updater.isNewer("0.10.0", "0.9.5"))
        assertTrue(Updater.isNewer("1.0", "0.9.9"))
    }

    @Test fun sameOrOlderVersionsAreNotUpdates() {
        assertFalse(Updater.isNewer("0.3.1", "0.3.1"))
        assertFalse(Updater.isNewer("v0.3.1", "0.3.1"))
        assertFalse(Updater.isNewer("0.3", "0.3.0"))
        assertFalse(Updater.isNewer("0.2.9", "0.3.1"))
    }
}
