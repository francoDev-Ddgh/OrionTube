package com.oriontube.app.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BottomNavigationTest {
    @Test fun searchKeepsHomeSelected() {
        assertEquals(Routes.HOME, bottomTabForRoute(Routes.SEARCH))
    }
    @Test fun principalTabsStaySelectable() {
        assertEquals(Routes.HOME, bottomTabForRoute(Routes.HOME))
        assertEquals(Routes.LIBRARY, bottomTabForRoute(Routes.LIBRARY))
        assertEquals(Routes.DOWNLOADS, bottomTabForRoute(Routes.DOWNLOADS))
        assertEquals(Routes.SETTINGS, bottomTabForRoute(Routes.SETTINGS))
    }
    @Test fun settingsSubscreensStayUnchanged() {
        assertNull(bottomTabForRoute(Routes.SETTINGS_STREAMING))
    }
}
