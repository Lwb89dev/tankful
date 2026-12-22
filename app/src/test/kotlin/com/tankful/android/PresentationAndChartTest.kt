package com.tankful.android

import com.tankful.android.data.db.SpecificationEntity
import com.tankful.android.ledger.ExpenseRow
import com.tankful.android.ledger.Logbook
import com.tankful.android.ledger.MaintenanceItemRow
import com.tankful.android.ledger.MaintenanceRow
import com.tankful.android.ledger.RefuelDraft
import com.tankful.android.ledger.VehicleRow
import com.tankful.android.model.ExpenseOrigin
import com.tankful.android.model.FuelKind
import com.tankful.android.money.Money
import com.tankful.android.odometer.OdometerDraft
import com.tankful.android.quantity.Quantity
import com.tankful.android.quantity.QuantityUnit
import com.tankful.android.time.InsightRange
import com.tankful.android.ui.ChartPoint
import com.tankful.android.ui.TimelineEntryKind
import com.tankful.android.ui.chartBounds
import com.tankful.android.ui.nearestBarIndex
import com.tankful.android.ui.nearestPointIndex
import com.tankful.android.ui.plotCoordinates
import com.tankful.android.ui.projectDashboard
import com.tankful.android.ui.projectGarage
import com.tankful.android.ui.projectInsights
import com.tankful.android.ui.projectTimeline
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PresentationAndChartTest {
    @Test
    fun chartBoundsHandlesSingleFlatAndReferenceLines() {
        val single = chartBounds(listOf(6.5f))
        assertTrue(single.min < 6.5f)
        assertTrue(single.max > 6.5f)
        assertEquals(3, single.ticks.size)

        val flat = chartBounds(listOf(7.0f, 7.0f, 7.0f))
        assertTrue(flat.min < 7.0f)
        assertTrue(flat.max > 7.0f)

        val withRef = chartBounds(listOf(6.0f, 6.4f), references = listOf(4.8f, 8.2f))
        assertTrue(withRef.min <= 4.8f)
        assertTrue(withRef.max >= 8.2f)
    }

    @Test
    fun plotCoordinatesAndNearestPointHitTestingWorkForTapAndScrub() {
        val singlePoint = listOf(ChartPoint("2026-10-01", "6.0 L/100 km", false, 6.0f, 1_000L))
        val singleCoord = plotCoordinates(singlePoint, 0f, 200f, 0f, 100f, 5f, 7f)
        assertEquals(100f, singleCoord[0].x, 0.01f)
        assertEquals(50f, singleCoord[0].y, 0.01f)

        val series = listOf(
            ChartPoint("2026-10-01", "6.0", false, 6.0f, 1_000L),
            ChartPoint("2026-10-02", "7.0", false, 7.0f, 2_000L),
            ChartPoint("2026-10-03", "5.0", false, 5.0f, 3_000L),
        )
        val coords = plotCoordinates(series, 0f, 200f, 0f, 100f, 4f, 8f)
        assertEquals(0, nearestPointIndex(12f, coords))
        assertEquals(1, nearestPointIndex(95f, coords))
        assertEquals(2, nearestPointIndex(190f, coords))

        assertEquals(0, nearestBarIndex(10f, 0f, 300f, 3))
        assertEquals(1, nearestBarIndex(150f, 0f, 300f, 3))
        assertEquals(2, nearestBarIndex(290f, 0f, 300f, 3))
        assertNull(nearestBarIndex(50f, 0f, 300f, 0))
    }

    @Test
    fun garagePutsActiveVehicleFirstAndNeverSortsByFormattedSpendString() {
        val book = Logbook()
        val t1 = Instant.parse("2026-01-01T10:00:00Z")
        val t2 = Instant.parse("2026-02-01T10:00:00Z")
        val v1 = VehicleRow("v1", t1, "Fiat", "Panda", 2020)
        val v2 = VehicleRow("v2", t2, "VW", "Golf", 2022)
        book.addVehicle(v1)
        book.addVehicle(v2)
        book.saveStandaloneExpense(ExpenseRow("e1", "v1", "legal.insurance", t1.toEpochMilli(), Money.of("EUR", 12000), null, ExpenseOrigin.STANDALONE, null))
        book.saveStandaloneExpense(ExpenseRow("e2", "v2", "legal.insurance", t2.toEpochMilli(), Money.of("EUR", 4500), null, ExpenseOrigin.STANDALONE, null))
        book.selectedVehicleId = "v2"

        val lines = projectGarage(book, imperial = false)
        assertEquals(listOf("v2", "v1"), lines.map { it.id })
        assertTrue(lines[0].selected)
        assertFalse(lines[1].selected)
    }

    @Test
    fun dashboardAndInsightsProduceSingleSignedDeltaImperialUnitsAndMonthlyBars() {
        val book = Logbook()
        val now = Instant.parse("2026-10-20T12:00:00Z")
        val t1 = Instant.parse("2026-10-01T10:00:00Z")
        val t2 = Instant.parse("2026-10-15T10:00:00Z")
        book.addVehicle(VehicleRow("v1", t1, "Toyota", "Yaris", 2021))
        book.saveRefuel(
            RefuelDraft("r1", "v1", t1, Quantity.of(QuantityUnit.MILLILITRE, 40_000), FuelKind.PETROL, currency = "EUR", unitPriceUnscaled = 1750, totalMinor = null, fullTank = true, stationName = "Eni", odometer = OdometerDraft("o1", t1, 10_000_000)),
            emptySet(),
            now,
        )
        book.saveRefuel(
            RefuelDraft("r2", "v1", t2, Quantity.of(QuantityUnit.MILLILITRE, 30_000), FuelKind.PETROL, currency = "EUR", unitPriceUnscaled = 1800, totalMinor = null, fullTank = true, stationName = "IP", odometer = OdometerDraft("o2", t2, 10_500_000)),
            emptySet(),
            now,
        )
        book.saveStandaloneExpense(ExpenseRow("e1", "v1", "legal.insurance", t2.toEpochMilli(), Money.of("EUR", 2500), "Parking", ExpenseOrigin.STANDALONE, null))

        val spec = SpecificationEntity(
            id = "s1", vehicleId = "v1", fuelKind = "PETROL",
            combinedUnit = "L_PER_100KM", combinedScale = 1, combinedUnscaled = 50,
            cityUnit = null, cityScale = null, cityUnscaled = null,
            highwayUnit = null, highwayScale = null, highwayUnscaled = null,
            urbanUnit = null, urbanScale = null, urbanUnscaled = null,
            extraUrbanUnit = null, extraUrbanScale = null, extraUrbanUnscaled = null,
            co2Scale = null, co2Unscaled = null, co2GramsPerMile = null,
            testCycle = "WLTP", measureKind = "LIQUID", source = "MANUAL",
            sourceUrl = null, retrievedAt = null, retrievalProtocol = null,
            isActive = true, deletedAt = null, revision = 1, installId = null, contentHash = null,
        )

        val dashMetric = projectDashboard(book, listOf(spec), now, ZoneOffset.UTC, imperial = false)
        assertEquals("6.0 L/100 km", dashMetric.hero)
        assertEquals("+1.0 L/100 km · +20.0%", dashMetric.deltaText)
        assertEquals("5.0 L/100 km (WLTP)", dashMetric.officialText)
        assertTrue(dashMetric.spendPerDistance.endsWith("/100 km"))
        assertTrue(dashMetric.spanValue.endsWith(" km"))

        val dashImperial = projectDashboard(book, listOf(spec), now, ZoneOffset.UTC, imperial = true)
        assertTrue(dashImperial.spendPerDistance.endsWith("/100 mi"))
        assertTrue(dashImperial.spanValue.endsWith(" mi"))

        val insights = projectInsights(book, listOf(spec), InsightRange.ALL_TIME, now, ZoneOffset.UTC, imperial = false)
        assertEquals(1, insights.points.size)
        assertEquals(5.0f, insights.officialPosition)
        assertEquals(6.0f, insights.averagePosition)
        assertEquals(1, insights.monthlySpend.size)
        assertEquals(2500L, insights.monthlySpend.single().otherMinor)
        assertTrue(insights.monthlySpend.single().fuelMinor > 0L)

        val timeline = projectTimeline(book, mapOf("legal.insurance" to "Insurance"), emptyMap(), imperial = false, zone = ZoneOffset.UTC)
        assertEquals(3, timeline.size)
        assertTrue(timeline.any { it.kind == TimelineEntryKind.EXPENSE && it.headline == "Insurance" })
        assertTrue(timeline.any { it.kind == TimelineEntryKind.REFUEL && it.headline == "IP" && it.detail.contains("30 L") })
    }

    @Test
    fun deleteVehicleTombstonesChildrenAndReplacesSelection() {
        val book = Logbook()
        val t1 = Instant.parse("2026-01-01T10:00:00Z")
        val t2 = Instant.parse("2026-02-01T10:00:00Z")
        book.addVehicle(VehicleRow("v1", t1, "Fiat", "500", 2019))
        book.addVehicle(VehicleRow("v2", t2, "Honda", "Civic", 2022))
        book.saveRefuel(
            RefuelDraft("r1", "v1", t1, Quantity.of(QuantityUnit.MILLILITRE, 35_000), FuelKind.PETROL, currency = "EUR", unitPriceUnscaled = 1700, totalMinor = null, fullTank = true, odometer = OdometerDraft("o1", t1, 50_000_000)),
            emptySet(),
            t2,
        )
        book.saveMaintenance(
            MaintenanceRow("m1", "v1", Money.of("EUR", 15000), null, null, false, "em1", null, null, timestampEpochMs = t1.toEpochMilli()),
            listOf(MaintenanceItemRow("mi1", "m1", "Oil")),
            emptySet(),
        )
        book.selectedVehicleId = "v1"

        book.deleteVehicle("v1")

        assertEquals("v2", book.selectedVehicleId)
        assertNotNull(book.vehicles["v1"]?.deletedAt)
        assertNotNull(book.refuels["r1"]?.deletedAt)
        assertNotNull(book.readings["o1"]?.deletedAt)
        assertNotNull(book.maintenance["m1"]?.deletedAt)
        assertNotNull(book.maintenanceItems["mi1"]?.deletedAt)
        assertTrue(book.expenses.values.filter { it.vehicleId == "v1" }.all { it.deletedAt != null })
    }
}
