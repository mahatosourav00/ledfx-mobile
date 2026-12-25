package org.ledfxmobile.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.ledfxmobile.app.model.DeviceConfig
import org.ledfxmobile.app.model.DeviceKind
import org.ledfxmobile.app.net.NearbyNetwork
import org.ledfxmobile.app.net.WifiScan
import org.ledfxmobile.app.net.WledDirect

class DirectConnectTest {
    @Test
    fun directLightSurvivesSaving() {
        val d = DeviceConfig(
            name = "Desk", kind = DeviceKind.WLED, host = WledDirect.AP_HOST, ledCount = 30,
            apSsid = "WLED-AP", apPassword = "wled1234",
        )
        val back = DeviceConfig.fromJson(d.toJson())
        assertEquals(d, back)
        assertTrue(back.isDirect)
    }

    @Test
    fun lightsSavedByOlderVersionsStayOnTheSharedNetwork() {
        val old = DeviceConfig(name = "Shelf", kind = DeviceKind.WLED, host = "192.168.1.5", ledCount = 60).toJson()
        old.remove("apSsid")
        old.remove("apPassword")
        assertFalse(DeviceConfig.fromJson(old).isDirect)
    }

    @Test
    fun scanListShowsWledFirstWithOneEntryPerName() {
        val list = WifiScan.rank(
            listOf(
                NearbyNetwork("Home", -40, true, 2412),
                NearbyNetwork("Home", -60, true, 2437),
                NearbyNetwork("Cafe 5G", -30, true, 5180),
                NearbyNetwork("", -20, false, 2412),
                NearbyNetwork("wled-desk", -80, true, 2462),
            )
        )
        assertEquals(listOf("wled-desk", "Home"), list.map { it.ssid })
        assertEquals(-40, list[1].level)
    }

    @Test
    fun accessPointDetailsAreCheckedBeforeAndroidSeesThem() {
        assertNull(WledDirect.checkDetails(WledDirect.DEFAULT_SSID, WledDirect.DEFAULT_PASSWORD))
        assertNull(WledDirect.checkDetails("Open light", ""))
        assertNotNull(WledDirect.checkDetails(" ", "wled1234"))
        assertNotNull(WledDirect.checkDetails("x".repeat(33), "wled1234"))
        assertNotNull(WledDirect.checkDetails("WLED-AP", "short"))
        assertNotNull(WledDirect.checkDetails("WLED-AP", "pässword1"))
    }
}
