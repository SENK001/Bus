package com.senk.bus.data

import com.senk.bus.data.dao.RouteDao
import com.senk.bus.data.dao.ScheduleDao
import com.senk.bus.data.entity.Route
import com.senk.bus.data.entity.Schedule

/**
 * Shared transactional merge used by clipboard import and AI screenshot import.
 *
 * Duplicate routes (same name + origin + destination) are reused, only missing departure times are
 * inserted, and at most one imported default wins. When `replaceDefaults` is false, routes already
 * marked as default are left untouched (used by AI import, which never proposes a default route).
 */
object RouteImporter {

    /**
     * @return [0] = number of routes processed, [1] = skipped invalid entries
     */
    @JvmStatic
    fun import(
        db: AppDatabase,
        routes: List<RouteTransferItem>,
        skippedEntries: Int,
        replaceDefaults: Boolean,
    ): IntArray {
        val stats = intArrayOf(0, skippedEntries)
        db.runInTransaction {
            val routeDao: RouteDao = db.routeDao()
            val scheduleDao: ScheduleDao = db.scheduleDao()
            if (replaceDefaults) {
                routeDao.clearAllDefaults()
            }
            val knownRoutes = ArrayList(routeDao.getAllRoutesSync())
            var defaultAssigned = false

            for ((name, origin, destination, isFavorite, isDefault, departureTimes) in routes) {
                val wantsDefault = isDefault && !defaultAssigned

                val existing = findExistingRoute(knownRoutes, name, origin, destination)
                val route: Route
                if (existing == null) {
                    route = Route()
                    route.name = name
                    route.origin = origin
                    route.destination = destination
                    route.isFavorite = isFavorite
                    route.isDefault = wantsDefault
                    route.id = routeDao.insert(route)
                    knownRoutes.add(route)
                } else {
                    route = existing
                    var changed = false
                    if (isFavorite && !route.isFavorite) {
                        route.isFavorite = true
                        changed = true
                    }
                    if (wantsDefault && !route.isDefault) {
                        route.isDefault = true
                        changed = true
                    }
                    if (changed) {
                        routeDao.update(route)
                    }
                }
                if (wantsDefault) {
                    defaultAssigned = true
                }

                val existingTimes = HashSet<String>()
                for (existingSchedule in scheduleDao.getSchedulesForRouteSync(route.id)) {
                    existingTimes.add(existingSchedule.departureTime)
                }
                for (departureTime in departureTimes) {
                    if (!existingTimes.add(departureTime)) {
                        // Duplicate within the payload or already stored: keep import idempotent.
                        continue
                    }
                    val schedule = Schedule()
                    schedule.routeId = route.id
                    schedule.departureTime = departureTime
                    scheduleDao.insert(schedule)
                }
                stats[0] += 1
            }
        }
        return stats
    }

    private fun findExistingRoute(
        routes: List<Route>,
        name: String,
        origin: String,
        destination: String,
    ): Route? {
        for (route in routes) {
            if (name == route.name && origin == route.origin && destination == route.destination) {
                return route
            }
        }
        return null
    }
}
