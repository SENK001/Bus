package com.senk.bus.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.senk.bus.data.entity.Route
import com.senk.bus.data.entity.Schedule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RouteImporterTest {

    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun importWithoutReplacingDefaults_preservesFlagsAndMergesTimesIdempotently() {
        val existing = Route().apply {
            name = "机场快线"
            origin = "公司"
            destination = "机场"
            isFavorite = true
            isDefault = true
        }
        existing.id = db.routeDao().insert(existing)
        db.scheduleDao().insert(
            Schedule().apply {
                routeId = existing.id
                departureTime = "08:30"
            },
        )

        val items = listOf(
            RouteTransferItem(
                name = "机场快线",
                origin = "公司",
                destination = "机场",
                isFavorite = false,
                isDefault = false,
                departureTimes = listOf("08:30", "09:15"),
            ),
            RouteTransferItem(
                name = "夜班接驳",
                origin = "机场",
                destination = "市区",
                isFavorite = false,
                isDefault = false,
                departureTimes = listOf("22:30"),
            ),
        )

        val stats = RouteImporter.import(
            db,
            items,
            skippedEntries = 1,
            replaceDefaults = false,
        )

        assertEquals(2, stats[0])
        assertEquals(1, stats[1])
        val routes = db.routeDao().getAllRoutesSync()
        assertEquals(2, routes.size)
        val airport = routes.first { it.name == "机场快线" }
        assertTrue(airport.isDefault)
        assertTrue(airport.isFavorite)
        assertEquals(
            listOf("08:30", "09:15"),
            db.scheduleDao().getSchedulesForRouteSync(airport.id).map { it.departureTime },
        )
        val night = routes.first { it.name == "夜班接驳" }
        assertFalse(night.isDefault)
        assertFalse(night.isFavorite)

        // Re-importing the same payload must neither duplicate routes nor duplicate times.
        RouteImporter.import(db, items, skippedEntries = 0, replaceDefaults = false)
        assertEquals(2, db.routeDao().getAllRoutesSync().size)
        assertEquals(3, db.scheduleDao().getAllSchedulesSync().size)
    }

    @Test
    fun clipboardStyleImport_clearsExistingDefaultsAndUsesFirstImportedDefault() {
        val existing = Route().apply {
            name = "旧默认"
            origin = "A"
            destination = "B"
            isDefault = true
        }
        existing.id = db.routeDao().insert(existing)

        val items = listOf(
            RouteTransferItem(
                name = "新路线一",
                origin = "A",
                destination = "C",
                isFavorite = false,
                isDefault = true,
                departureTimes = listOf("07:00"),
            ),
            RouteTransferItem(
                name = "新路线二",
                origin = "A",
                destination = "D",
                isFavorite = false,
                isDefault = true,
                departureTimes = listOf("08:00"),
            ),
        )

        RouteImporter.import(db, items, skippedEntries = 0, replaceDefaults = true)

        val defaults = db.routeDao().getAllRoutesSync().filter { it.isDefault }
        assertEquals(1, defaults.size)
        assertEquals("新路线一", defaults[0].name)
        assertFalse(db.routeDao().getById(existing.id)!!.isDefault)
    }
}
