package com.tankful.android.ui

import com.tankful.android.consumption.AggregateRate
import com.tankful.android.consumption.ComparisonDirection
import com.tankful.android.consumption.IntervalResult
import com.tankful.android.consumption.OfficialFigure
import com.tankful.android.consumption.SeriesFill
import com.tankful.android.consumption.VehicleSpecification
import com.tankful.android.consumption.compareOfficial
import com.tankful.android.consumption.computeIntervals
import com.tankful.android.consumption.displayKgPer100Km
import com.tankful.android.consumption.displayKmPerMajor
import com.tankful.android.consumption.displayLitresPer100Km
import com.tankful.android.consumption.intervalsClosedIn
import com.tankful.android.consumption.observedFuelPerDistance
import com.tankful.android.consumption.summarize
import com.tankful.android.data.db.SpecificationEntity
import com.tankful.android.ledger.Logbook
import com.tankful.android.ledger.RefuelRow
import com.tankful.android.model.EconomyPreference
import com.tankful.android.model.ExpenseOrigin
import com.tankful.android.model.FuelKind
import com.tankful.android.model.MeasureKind
import com.tankful.android.model.OdometerSource
import com.tankful.android.model.Powertrain
import com.tankful.android.model.TestCycle
import com.tankful.android.money.TankfulRounding
import com.tankful.android.money.costPer100KmMinor
import com.tankful.android.money.currencyMinorScale
import com.tankful.android.money.sumByCurrency
import com.tankful.android.odometer.SpanPoint
import com.tankful.android.odometer.odometerSpanMetres
import com.tankful.android.quantity.FuelUnits
import com.tankful.android.quantity.QuantityUnit
import com.tankful.android.quantity.distancePerMoney
import com.tankful.android.quantity.displayOneDecimal
import com.tankful.android.quantity.odometerText
import com.tankful.android.quantity.quantityEntryText
import com.tankful.android.time.InsightRange
import com.tankful.android.time.insightWindow
import java.math.BigDecimal
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

data class VehicleChip(
    val id: String,
    val name: String,
    val selected: Boolean,
)

data class DashboardUi(
    val vehicleId: String?,
    val name: String,
    val subtitle: String,
    val vehicles: List<VehicleChip>,
    val hero: String,
    val secondary: String?,
    val liquidOnly: Boolean,
    val showOpen: Boolean,
    val direction: ComparisonDirection?,
    val deltaText: String?,
    val officialText: String?,
    val monthSpend: String,
    val spanValue: String,
    val spendPerDistance: String,
    val latestOdometer: String,
    val ownership: String?,
    val trend: List<ChartPoint>,
    val averagePosition: Float?,
    val officialPosition: Float?,
    val rateUnit: String,
    val emptyGarage: Boolean,
)

data class ChartPoint(
    val label: String,
    val text: String,
    val hollow: Boolean,
    val position: Float,
    val atMillis: Long = 0L,
    val shortLabel: String = label,
    val fullDate: String = label,
    val detail: String? = null,
    val refuelId: String? = null,
)

data class MonthlySpendBar(
    val yearMonth: String,
    val shortLabel: String,
    val fullLabel: String,
    val fuelMinor: Long,
    val otherMinor: Long,
    val totalMinor: Long,
    val currency: String,
    val totalText: String,
    val fuelText: String,
    val otherText: String,
)

data class InsightUi(
    val vehicleName: String,
    val hero: String,
    val intervalCount: Int,
    val periodSpend: String,
    val periodDistance: String,
    val points: List<ChartPoint>,
    val averagePosition: Float?,
    val officialPosition: Float?,
    val officialLabel: String?,
    val spend: List<ChartPoint>,
    val spendUnit: String,
    val spendAveragePosition: Float?,
    val monthlySpend: List<MonthlySpendBar>,
    val best: String?,
    val worst: String?,
    val low: Int,
    val direction: ComparisonDirection?,
    val deltaText: String?,
    val secondaryPoints: List<ChartPoint> = emptyList(),
    val secondaryAveragePosition: Float? = null,
    val secondaryFuel: String? = null,
    val rateUnit: String = "",
    val economyPreference: String = EconomyPreference.L_PER_100KM.name,
)

data class GarageLine(
    val id: String,
    val name: String,
    val make: String,
    val model: String,
    val year: Int,
    val plate: String?,
    val fuel: String,
    val secondaryFuel: String?,
    val powertrain: String,
    val odometer: String,
    val consumption: String,
    val secondary: String?,
    val spend: String,
    val refuelCount: Int,
    val titledByNick: Boolean,
    val selected: Boolean,
    val createdAtMs: Long,
    val spendMinor: Long?,
)

enum class TimelineEntryKind { REFUEL, ODOMETER, EXPENSE, MAINTENANCE }

data class TimelineLine(
    val id: String,
    val kind: TimelineEntryKind,
    val whenMillis: Long,
    val monthKey: String,
    val monthLabel: String,
    val dateLabel: String,
    val fuel: String?,
    val headline: String,
    val amountText: String?,
    val detail: String,
    val note: String?,
    val fullTank: Boolean = false,
    val searchBlob: String = "",
)

fun startDestination(liveVehicles: Int): String {
    if (liveVehicles == 0) return "first-run"
    return "home"
}

fun projectDashboard(
    book: Logbook,
    specs: List<SpecificationEntity>,
    now: Instant,
    zone: ZoneId,
    imperial: Boolean = false,
): DashboardUi {
    val vehicle = selected(book) ?: return blankDashboard()
    val fuel = fuelOrPetrol(vehicle.primaryFuel)
    val fills = fills(book, vehicle.id)
    val intervals = intervalsFor(book, vehicle.id, fuel)
    val summary = summarize(intervals, confirmed(book))
    val pref = vehicle.economyPreference
    val hero = heroText(summary.average, fuel, pref)
    val secondaryFuel = vehicle.secondaryFuel?.let { fuelOrNull(it) }
    val secondary = secondaryFuel?.let { other ->
        val otherSummary = summarize(intervalsFor(book, vehicle.id, other), confirmed(book))
        otherSummary.average?.let { rate -> "${other.name} ${heroText(rate, other, defaultPrefFor(other, pref))}" }
    }
    val spec = activeSpec(specs, vehicle.id, fuel)
    val powertrain = powertrainOf(vehicle.powertrain)
    val comparison = compareOfficial(fuel, summary.average, spec, powertrain)
    val comparable = comparison as? com.tankful.android.consumption.OfficialComparison.Comparable
    val month = monthCards(book, vehicle.id, now, zone, imperial)
    val allPoints = consumptionPoints(intervals, fills, fuel, pref, zone, imperial)
    val trend = allPoints.takeLast(8)
    val avgPos = summary.average?.let { ratePositionOf(it, fuel, pref) }
    val officialPos = comparable?.let { officialPositionOf(it.official.toBigDecimal(), fuel, pref) }
    val officialText = comparable?.let {
        "${officialFormatted(it.official.toBigDecimal(), fuel, pref)} (${it.cycle.name})"
    }
    val latestOdo = latestOdometer(book, vehicle.id, imperial)
    val liveVehicles = book.vehicles.values
        .filter { it.deletedAt == null }
        .sortedWith(compareBy<com.tankful.android.ledger.VehicleRow>({ it.id != vehicle.id }, { it.createdAt }, { it.id }))
    val chips = liveVehicles.map { VehicleChip(it.id, vehicleTitle(it), it.id == vehicle.id) }
    val subtitleParts = buildList {
        add(vehicle.modelYear.toString())
        if (!vehicle.plate.isNullOrBlank()) add(vehicle.plate)
        if (latestOdo != "—") add(latestOdo)
    }
    return DashboardUi(
        vehicleId = vehicle.id,
        name = vehicleTitle(vehicle),
        subtitle = subtitleParts.joinToString(" · "),
        vehicles = chips,
        hero = hero,
        secondary = secondary,
        liquidOnly = powertrain == Powertrain.PHEV,
        showOpen = summary.open != null && summary.average == null,
        direction = comparable?.direction,
        deltaText = comparable?.let { formatDelta(it, fuel) },
        officialText = officialText,
        monthSpend = month.spend,
        spanValue = month.span,
        spendPerDistance = month.perDistance,
        latestOdometer = latestOdo,
        ownership = ownership(book, vehicle.id, vehicle.purchasePriceMinor, vehicle.purchaseCurrency),
        trend = trend,
        averagePosition = avgPos,
        officialPosition = officialPos,
        rateUnit = rateUnitOf(fuel.name, pref),
        emptyGarage = false,
    )
}

fun projectInsights(
    book: Logbook,
    specs: List<SpecificationEntity>,
    range: InsightRange,
    now: Instant,
    zone: ZoneId,
    imperial: Boolean,
): InsightUi {
    val vehicle = selected(book) ?: return blankInsights()
    val fuel = fuelOrPetrol(vehicle.primaryFuel)
    val pref = vehicle.economyPreference
    val window = insightWindow(range, now, zone)
    val fills = fills(book, vehicle.id)
    val all = intervalsFor(book, vehicle.id, fuel)
    val closing = fills.associate { it.id to it.timestampEpochMs }
    val start = window.start?.toEpochMilli()
    val end = window.end?.toEpochMilli()
    val closed = intervalsClosedIn(all, closing, start, end)
    val summary = summarize(closed, confirmed(book))
    val points = consumptionPoints(closed, fills, fuel, pref, zone, imperial)
    val secondaryKind = vehicle.secondaryFuel?.let { fuelOrNull(it) }
    val secondaryPref = secondaryKind?.let { defaultPrefFor(it, pref) } ?: EconomyPreference.L_PER_100KM.name
    val secondaryClosed = secondaryKind?.let { kind ->
        intervalsClosedIn(intervalsFor(book, vehicle.id, kind), closing, start, end)
    }.orEmpty()
    val secondaryPoints = secondaryKind?.let { kind ->
        consumptionPoints(secondaryClosed, fills, kind, secondaryPref, zone, imperial)
    }.orEmpty()
    val secondarySummary = secondaryKind?.let { summarize(secondaryClosed, confirmed(book)) }
    val spec = activeSpec(specs, vehicle.id, fuel)
    val comparison = compareOfficial(fuel, summary.average, spec, powertrainOf(vehicle.powertrain))
    val comparable = comparison as? com.tankful.android.consumption.OfficialComparison.Comparable
    val spendList = spendPoints(book, vehicle.id, window, zone, imperial)
    val spendUnit = spendList.firstOrNull()?.text?.substringAfter(' ').orEmpty()
    val spendAvg = if (spendList.isNotEmpty()) {
        (spendList.sumOf { it.position.toDouble() } / spendList.size).toFloat()
    } else {
        null
    }
    val periodExpenses = expensesOf(book, vehicle.id)
        .filter { window.contains(Instant.ofEpochMilli(it.timestampEpochMs)) }
    val periodSpend = formatSums(sumByCurrency(periodExpenses.map { it.total }))
    val periodReadings = book.readings.values
        .filter { it.vehicleId == vehicle.id && it.deletedAt == null && window.contains(it.timestamp) }
        .map { SpanPoint(it.timestamp, it.id, it.metres, it.epochId) }
    val periodSpan = odometerSpanMetres(periodReadings)
    val periodDistance = formatSpan(periodSpan, imperial)
    val monthly = monthlySpendBars(periodExpenses, zone)
    return InsightUi(
        vehicleName = vehicleTitle(vehicle),
        hero = heroText(summary.average, fuel, pref),
        intervalCount = points.size,
        periodSpend = periodSpend,
        periodDistance = periodDistance,
        points = points,
        averagePosition = summary.average?.let { ratePositionOf(it, fuel, pref) },
        officialPosition = comparable?.let { officialPositionOf(it.official.toBigDecimal(), fuel, pref) },
        officialLabel = comparable?.let { "${it.cycle.name} ${officialFormatted(it.official.toBigDecimal(), fuel, pref)}" },
        spend = spendList,
        spendUnit = spendUnit,
        spendAveragePosition = spendAvg,
        monthlySpend = monthly,
        best = summary.best?.let { heroText(AggregateRate(it.fuel, it.distance), fuel, pref) },
        worst = summary.worst?.let { heroText(AggregateRate(it.fuel, it.distance), fuel, pref) },
        low = summary.lowConfidenceCount,
        direction = comparable?.direction,
        deltaText = comparable?.let { formatDelta(it, fuel) },
        secondaryPoints = secondaryPoints,
        secondaryAveragePosition = secondaryKind?.let { kind ->
            secondarySummary?.average?.let { ratePositionOf(it, kind, secondaryPref) }
        },
        secondaryFuel = secondaryKind?.name,
        rateUnit = rateUnitOf(fuel.name, pref),
        economyPreference = pref,
    )
}

internal fun rateUnitOf(
    fuelName: String,
    preference: String = EconomyPreference.L_PER_100KM.name,
): String {
    if (fuelName == FuelKind.ELECTRIC.name || fuelName == FuelKind.HYDROGEN.name) return ""
    if (fuelName == FuelKind.CNG.name) {
        return if (preference == EconomyPreference.KM_PER_KG.name) "km/kg" else "kg/100 km"
    }
    return if (preference == EconomyPreference.KM_PER_L.name) "km/L" else "L/100 km"
}

private fun consumptionPoints(
    closed: List<IntervalResult>,
    fills: List<SeriesFill>,
    fuel: FuelKind,
    preference: String,
    zone: ZoneId,
    imperial: Boolean,
): List<ChartPoint> {
    val closing = fills.associate { it.id to it.timestampEpochMs }
    val locale = Locale.getDefault()
    return closed.filterIsInstance<IntervalResult.Valid>().map { interval ->
        val at = closing[interval.closingRefuelId] ?: 0L
        val rate = AggregateRate(interval.fuel, interval.distance)
        val text = heroText(rate, fuel, preference)
        val hollow = interval.confidence == com.tankful.android.consumption.Confidence.LOW
        val fuelQty = quantityEntryText(interval.fuel.amount, fuel, imperial)
        val qtyUnit = when {
            fuel == FuelKind.CNG -> "kg"
            imperial -> "gal"
            else -> "L"
        }
        val dist = formatSpan(interval.distance.metres, imperial)
        ChartPoint(
            label = chartDate(at, zone),
            text = text,
            hollow = hollow,
            position = ratePositionOf(rate, fuel, preference),
            atMillis = at,
            shortLabel = shortChartDate(at, zone, locale),
            fullDate = mediumChartDate(at, zone, locale),
            detail = "$fuelQty $qtyUnit · $dist",
            refuelId = interval.closingRefuelId,
        )
    }.sortedBy { it.atMillis }
}

private fun monthlySpendBars(
    expenses: List<com.tankful.android.ledger.ExpenseRow>,
    zone: ZoneId,
): List<MonthlySpendBar> {
    if (expenses.isEmpty()) return emptyList()
    val currencies = expenses.map { it.total.currency }.distinct()
    if (currencies.size != 1) return emptyList()
    val currency = currencies.single()
    val locale = Locale.getDefault()
    val grouped = expenses.groupBy { row ->
        YearMonth.from(Instant.ofEpochMilli(row.timestampEpochMs).atZone(zone))
    }
    val months = grouped.keys.sorted().takeLast(12)
    val multiYear = months.map { it.year }.distinct().size > 1
    val shortFmt = DateTimeFormatter.ofPattern(if (multiYear) "MMM yy" else "MMM", locale)
    val fullFmt = DateTimeFormatter.ofPattern("MMMM yyyy", locale)
    return months.map { ym ->
        val rows = grouped.getValue(ym)
        val fuelMinor = rows.filter { it.origin == ExpenseOrigin.REFUEL }.sumOf { it.total.minorUnits }
        val otherMinor = rows.filter { it.origin != ExpenseOrigin.REFUEL }.sumOf { it.total.minorUnits }
        val totalMinor = fuelMinor + otherMinor
        MonthlySpendBar(
            yearMonth = ym.toString(),
            shortLabel = ym.format(shortFmt),
            fullLabel = ym.format(fullFmt).replaceFirstChar { it.titlecase(locale) },
            fuelMinor = fuelMinor,
            otherMinor = otherMinor,
            totalMinor = totalMinor,
            currency = currency,
            totalText = formatMinor(currency, totalMinor),
            fuelText = formatMinor(currency, fuelMinor),
            otherText = formatMinor(currency, otherMinor),
        )
    }
}

private fun chartDate(epochMs: Long, zone: ZoneId): String {
    if (epochMs <= 0L) return "—"
    return Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate().toString()
}

private fun shortChartDate(epochMs: Long, zone: ZoneId, locale: Locale): String {
    if (epochMs <= 0L) return "—"
    val fmt = DateTimeFormatter.ofPattern("d MMM", locale)
    return Instant.ofEpochMilli(epochMs).atZone(zone).format(fmt)
}

private fun mediumChartDate(epochMs: Long, zone: ZoneId, locale: Locale): String {
    if (epochMs <= 0L) return "—"
    val fmt = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    return Instant.ofEpochMilli(epochMs).atZone(zone).format(fmt)
}

fun projectGarage(book: Logbook, imperial: Boolean): List<GarageLine> {
    val active = selected(book)?.id
    val live = book.vehicles.values.filter { it.deletedAt == null }
    val lines = live.map { vehicle ->
        val fuel = fuelOrPetrol(vehicle.primaryFuel)
        val pref = vehicle.economyPreference
        val summary = summarize(intervalsFor(book, vehicle.id, fuel), confirmed(book))
        val secondaryFuel = vehicle.secondaryFuel?.let { fuelOrNull(it) }
        val secondary = secondaryFuel?.let { other ->
            summarize(intervalsFor(book, vehicle.id, other), confirmed(book)).average?.let { rate ->
                "${other.name} ${heroText(rate, other, defaultPrefFor(other, pref))}"
            }
        }
        val sums = sumByCurrency(expensesOf(book, vehicle.id).map { it.total })
        val singleMinor = if (sums.size == 1) sums.values.single() else null
        val nick = vehicle.nickname?.trim().orEmpty()
        val refuelCount = book.refuels.values.count { it.vehicleId == vehicle.id && it.deletedAt == null }
        GarageLine(
            id = vehicle.id,
            name = if (nick.isNotEmpty()) nick else "${vehicle.manufacturer} ${vehicle.model}",
            make = vehicle.manufacturer,
            model = vehicle.model,
            year = vehicle.modelYear,
            plate = vehicle.plate,
            fuel = vehicle.primaryFuel,
            secondaryFuel = vehicle.secondaryFuel,
            powertrain = vehicle.powertrain,
            odometer = latestOdometer(book, vehicle.id, imperial),
            consumption = heroText(summary.average, fuel, pref),
            secondary = secondary,
            spend = formatSums(sums),
            refuelCount = refuelCount,
            titledByNick = nick.isNotEmpty(),
            selected = vehicle.id == active,
            createdAtMs = vehicle.createdAt.toEpochMilli(),
            spendMinor = singleMinor,
        )
    }
    return lines.sortedWith(
        compareByDescending<GarageLine> { it.selected }
            .thenBy { it.createdAtMs }
            .thenBy { it.id },
    )
}

fun projectTimeline(
    book: Logbook,
    categoryNames: Map<String, String>,
    serviceNames: Map<String, String>,
    imperial: Boolean,
    zone: ZoneId = ZoneId.systemDefault(),
): List<TimelineLine> {
    val vehicle = selected(book)
    val vehicleId = vehicle?.id
    val locale = Locale.getDefault()
    val monthFmt = DateTimeFormatter.ofPattern("MMMM yyyy", locale)
    val lines = mutableListOf<TimelineLine>()

    fun monthInfo(epochMs: Long): Triple<String, String, String> {
        if (epochMs <= 0L) return Triple("", "", "—")
        val zoned = Instant.ofEpochMilli(epochMs).atZone(zone)
        val ym = YearMonth.from(zoned)
        val label = ym.format(monthFmt).replaceFirstChar { it.titlecase(locale) }
        return Triple(ym.toString(), label, mediumChartDate(epochMs, zone, locale))
    }

    for (refuel in book.refuels.values) {
        if (refuel.deletedAt != null) continue
        if (vehicleId != null && refuel.vehicleId != vehicleId) continue
        val (mKey, mLabel, dLabel) = monthInfo(refuel.timestampEpochMs)
        val money = formatMinor(refuel.total.currency, refuel.total.minorUnits)
        val qty = quantityEntryText(refuel.quantity.amount, refuel.fuelKind, imperial)
        val qtyUnit = when {
            refuel.fuelKind == FuelKind.CNG -> "kg"
            imperial -> "gal"
            else -> "L"
        }
        val reading = refuel.odometerReadingId?.let { book.readings[it] }?.takeIf { it.deletedAt == null }
        val odoText = reading?.let { odometerText(it.metres, imperial) }
        val detailParts = buildList {
            add("$qty $qtyUnit")
            if (odoText != null) add(odoText)
        }
        val station = refuel.stationName?.trim().orEmpty()
        val blob = listOf(station, refuel.note.orEmpty(), refuel.fuelKind.name, money, dLabel, mLabel)
            .joinToString(" ").lowercase(locale)
        lines += TimelineLine(
            id = refuel.id,
            kind = TimelineEntryKind.REFUEL,
            whenMillis = refuel.timestampEpochMs,
            monthKey = mKey,
            monthLabel = mLabel,
            dateLabel = dLabel,
            fuel = refuel.fuelKind.name,
            headline = station,
            amountText = money,
            detail = detailParts.joinToString(" · "),
            note = refuel.note?.trim()?.takeIf { it.isNotEmpty() },
            fullTank = refuel.fullTank,
            searchBlob = blob,
        )
    }

    for (reading in book.readings.values) {
        val manual = reading.source == OdometerSource.MANUAL && reading.deletedAt == null
        if (!manual) continue
        if (vehicleId != null && reading.vehicleId != vehicleId) continue
        val at = reading.timestamp.toEpochMilli()
        val (mKey, mLabel, dLabel) = monthInfo(at)
        val odo = odometerText(reading.metres, imperial)
        val blob = listOf("odometer", "km", odo, reading.note.orEmpty(), dLabel, mLabel)
            .joinToString(" ").lowercase(locale)
        lines += TimelineLine(
            id = reading.id,
            kind = TimelineEntryKind.ODOMETER,
            whenMillis = at,
            monthKey = mKey,
            monthLabel = mLabel,
            dateLabel = dLabel,
            fuel = null,
            headline = "",
            amountText = odo,
            detail = reading.reason?.lowercase(locale)?.replace('_', ' ').orEmpty(),
            note = reading.note?.trim()?.takeIf { it.isNotEmpty() },
            searchBlob = blob,
        )
    }

    for (expense in book.expenses.values) {
        val standalone = expense.origin == ExpenseOrigin.STANDALONE && expense.deletedAt == null
        if (!standalone) continue
        if (vehicleId != null && expense.vehicleId != vehicleId) continue
        val (mKey, mLabel, dLabel) = monthInfo(expense.timestampEpochMs)
        val money = formatMinor(expense.total.currency, expense.total.minorUnits)
        val catName = categoryNames[expense.categoryId] ?: expense.categoryId.substringAfter('.').replace('_', ' ')
        val blob = listOf(catName, expense.note.orEmpty(), money, dLabel, mLabel)
            .joinToString(" ").lowercase(locale)
        lines += TimelineLine(
            id = expense.id,
            kind = TimelineEntryKind.EXPENSE,
            whenMillis = expense.timestampEpochMs,
            monthKey = mKey,
            monthLabel = mLabel,
            dateLabel = dLabel,
            fuel = null,
            headline = catName,
            amountText = money,
            detail = "",
            note = expense.note?.trim()?.takeIf { it.isNotEmpty() },
            searchBlob = blob,
        )
    }

    for (record in book.maintenance.values) {
        if (record.deletedAt != null) continue
        if (vehicleId != null && record.vehicleId != vehicleId) continue
        val (mKey, mLabel, dLabel) = monthInfo(record.timestampEpochMs)
        val money = formatMinor(record.total.currency, record.total.minorUnits)
        val serviceName = serviceNames[record.serviceTypeId] ?: record.serviceTypeId.replace('_', ' ')
        val provider = record.providerId?.trim().orEmpty()
        val detailParts = buildList {
            if (provider.isNotEmpty()) add(provider)
            record.labour?.let { add(formatMinor(it.currency, it.minorUnits)) }
        }
        val blob = listOf(serviceName, provider, record.note.orEmpty(), money, dLabel, mLabel)
            .joinToString(" ").lowercase(locale)
        lines += TimelineLine(
            id = record.id,
            kind = TimelineEntryKind.MAINTENANCE,
            whenMillis = record.timestampEpochMs,
            monthKey = mKey,
            monthLabel = mLabel,
            dateLabel = dLabel,
            fuel = null,
            headline = serviceName,
            amountText = money,
            detail = detailParts.joinToString(" · "),
            note = record.note?.trim()?.takeIf { it.isNotEmpty() },
            searchBlob = blob,
        )
    }

    return lines.sortedWith(compareByDescending<TimelineLine> { it.whenMillis }.thenByDescending { it.id })
}

private data class MonthCards(val spend: String, val span: String, val perDistance: String)

private fun monthCards(
    book: Logbook,
    vehicleId: String,
    now: Instant,
    zone: ZoneId,
    imperial: Boolean,
): MonthCards {
    val window = insightWindow(InsightRange.CURRENT_MONTH, now, zone)
    val refuels = book.refuels.values.filter { row ->
        row.vehicleId == vehicleId && row.deletedAt == null && window.contains(Instant.ofEpochMilli(row.timestampEpochMs))
    }
    val spend = sumByCurrency(refuels.map { it.total })
    val points = book.readings.values.filter { reading ->
        reading.vehicleId == vehicleId && reading.deletedAt == null && window.contains(reading.timestamp)
    }.map { SpanPoint(it.timestamp, it.id, it.metres, it.epochId) }
    val span = odometerSpanMetres(points)
    val perDistance = spendPerSpan(spend, span, imperial)
    val spanText = formatSpan(span, imperial)
    return MonthCards(formatSums(spend), spanText, perDistance)
}

private fun formatSpan(spanMetres: Long?, imperial: Boolean): String {
    if (spanMetres == null || spanMetres <= 0L) return "—"
    return if (imperial) {
        val mileMetres = FuelUnits.mileKilometres.multiply(BigDecimal("1000"))
        val miles = BigDecimal.valueOf(spanMetres).divide(mileMetres, 6, TankfulRounding.mode)
        "${displayOneDecimal(miles).toPlainString()} mi"
    } else {
        "${displayOneDecimal(BigDecimal.valueOf(spanMetres).movePointLeft(3)).toPlainString()} km"
    }
}

private fun spendPerSpan(spend: Map<String, Long>, span: Long?, imperial: Boolean): String {
    if (span == null || span <= 0L || spend.size != 1) return "—"
    val entry = spend.entries.single()
    if (!imperial) {
        val minor = costPer100KmMinor(entry.value, span)
        return "${formatMinor(entry.key, minor)}/100 km"
    }
    val mileMetres = FuelUnits.mileKilometres.multiply(BigDecimal("1000"))
    val miles = BigDecimal.valueOf(span).divide(mileMetres, 6, TankfulRounding.mode)
    if (miles.signum() <= 0) return "—"
    val minor = BigDecimal.valueOf(entry.value)
        .multiply(BigDecimal("100"))
        .divide(miles, 0, TankfulRounding.mode)
        .longValueExact()
    return "${formatMinor(entry.key, minor)}/100 mi"
}

private fun ownership(book: Logbook, vehicleId: String, price: Long?, currency: String?): String? {
    val sums = sumByCurrency(expensesOf(book, vehicleId).map { it.total })
    if (price == null || currency == null) return formatSums(sums).ifBlank { null }
    if (sums.isEmpty()) return formatMinor(currency, price)
    if (sums.size == 1 && currency in sums) return formatMinor(currency, price + sums.getValue(currency))
    return formatSums(sums)
}

private fun expensesOf(book: Logbook, vehicleId: String) =
    book.expenses.values.filter { it.vehicleId == vehicleId && it.deletedAt == null }

fun blankInsights(): InsightUi = InsightUi(
    vehicleName = "",
    hero = "—",
    intervalCount = 0,
    periodSpend = "—",
    periodDistance = "—",
    points = emptyList(),
    averagePosition = null,
    officialPosition = null,
    officialLabel = null,
    spend = emptyList(),
    spendUnit = "",
    spendAveragePosition = null,
    monthlySpend = emptyList(),
    best = null,
    worst = null,
    low = 0,
    direction = null,
    deltaText = null,
)

private fun latestOdometer(book: Logbook, vehicleId: String, imperial: Boolean): String {
    val reading = book.readings.values
        .filter { it.vehicleId == vehicleId && it.deletedAt == null }
        .maxWithOrNull(compareBy({ it.timestamp }, { it.id }))
    if (reading == null) return "—"
    return odometerText(reading.metres, imperial)
}

private fun spendPoints(
    book: Logbook,
    vehicleId: String,
    window: com.tankful.android.time.HalfOpenInstant,
    zone: ZoneId,
    imperial: Boolean,
): List<ChartPoint> {
    val readings = book.readings.values
        .filter { it.vehicleId == vehicleId && it.deletedAt == null }
        .sortedWith(compareBy({ it.timestamp }, { it.id }))
    val locale = Locale.getDefault()
    val points = mutableListOf<ChartPoint>()
    for (reading in readings) {
        if (!window.contains(reading.timestamp)) continue
        val previous = readings.lastOrNull { earlier(it, reading) }
        if (previous == null) continue
        val span = reading.metres - previous.metres
        val stop = spendOfStop(book, vehicleId, reading) ?: continue
        val text = distancePerMoney(span, stop.minor, stop.currency, imperial) ?: continue
        val position = text.substringBefore(' ').toFloatOrNull() ?: continue
        val at = reading.timestamp.toEpochMilli()
        val distText = formatSpan(span, imperial)
        val moneyText = formatMinor(stop.currency, stop.minor)
        points += ChartPoint(
            label = chartDate(at, zone),
            text = text,
            hollow = false,
            position = position,
            atMillis = at,
            shortLabel = shortChartDate(at, zone, locale),
            fullDate = mediumChartDate(at, zone, locale),
            detail = "$distText · $moneyText",
            refuelId = stop.refuelId,
        )
    }
    return points.sortedBy { it.atMillis }
}

private fun earlier(candidate: com.tankful.android.ledger.ReadingRow, reading: com.tankful.android.ledger.ReadingRow): Boolean {
    if (candidate.epochId != reading.epochId) return false
    if (candidate.timestamp < reading.timestamp) return true
    return candidate.timestamp == reading.timestamp && candidate.id < reading.id
}

private data class StopSpend(val currency: String, val minor: Long, val refuelId: String?)

private fun spendOfStop(book: Logbook, vehicleId: String, reading: com.tankful.android.ledger.ReadingRow): StopSpend? {
    val linked = book.refuels.values.filter { row ->
        row.vehicleId == vehicleId && row.deletedAt == null && row.odometerReadingId == reading.id
    }
    val matches = linked.ifEmpty {
        val at = reading.timestamp.toEpochMilli()
        book.refuels.values.filter { row ->
            row.vehicleId == vehicleId && row.deletedAt == null && kotlin.math.abs(row.timestampEpochMs - at) <= 2_000L
        }
    }
    val sums = sumByCurrency(matches.map { it.total })
    if (sums.size != 1) return null
    val entry = sums.entries.single()
    return StopSpend(entry.key, entry.value, matches.firstOrNull()?.id)
}

fun blankDashboard(): DashboardUi {
    return DashboardUi(
        vehicleId = null,
        name = "",
        subtitle = "",
        vehicles = emptyList(),
        hero = "—",
        secondary = null,
        liquidOnly = false,
        showOpen = false,
        direction = null,
        deltaText = null,
        officialText = null,
        monthSpend = "—",
        spanValue = "—",
        spendPerDistance = "—",
        latestOdometer = "—",
        ownership = null,
        trend = emptyList(),
        averagePosition = null,
        officialPosition = null,
        rateUnit = "",
        emptyGarage = true,
    )
}

private fun selected(book: Logbook) = book.vehicles.values.firstOrNull { it.id == book.selectedVehicleId && it.deletedAt == null }
    ?: book.vehicles.values.filter { it.deletedAt == null }.minWithOrNull(compareBy({ it.createdAt }, { it.id }))

private fun activeSpec(specs: List<SpecificationEntity>, vehicleId: String, fuel: FuelKind): VehicleSpecification? {
    return specs.mapNotNull { toSpec(it) }.firstOrNull { it.vehicleId == vehicleId && it.fuelKind == fuel && it.active }
}

private fun confirmed(book: Logbook): Set<String> {
    return book.judgements.values.filter { it.confirmed && it.deletedAt == null }.map { it.id }.toSet()
}

private fun fills(book: Logbook, vehicleId: String): List<SeriesFill> {
    return book.refuels.values.filter { it.vehicleId == vehicleId && it.deletedAt == null }.map { refuel ->
        val reading = refuel.odometerReadingId?.let { book.readings[it] }
        SeriesFill(
            id = refuel.id,
            vehicleId = refuel.vehicleId,
            fuelKind = refuel.fuelKind,
            timestampEpochMs = refuel.timestampEpochMs,
            odometerMetres = reading?.metres,
            epochId = reading?.epochId,
            quantity = refuel.quantity,
            fullTank = refuel.fullTank,
        )
    }
}

private fun intervalsFor(book: Logbook, vehicleId: String, fuel: FuelKind): List<IntervalResult> {
    val ids = book.refuels.values.filter { it.vehicleId == vehicleId && it.fuelKind == fuel }.map { it.id }.toSet()
    return computeIntervals(fills(book, vehicleId)).filter { openingId(it) in ids }
}

private fun openingId(interval: IntervalResult): String {
    return when (interval) {
        is IntervalResult.Valid -> interval.openingRefuelId
        is IntervalResult.Open -> interval.openingRefuelId
        is IntervalResult.Invalid -> interval.openingRefuelId
    }
}

private fun defaultPrefFor(fuel: FuelKind, primaryPref: String): String {
    val perMajor = primaryPref == EconomyPreference.KM_PER_L.name || primaryPref == EconomyPreference.KM_PER_KG.name
    return if (fuel == FuelKind.CNG) {
        if (perMajor) EconomyPreference.KM_PER_KG.name else EconomyPreference.KG_PER_100KM.name
    } else {
        if (perMajor) EconomyPreference.KM_PER_L.name else EconomyPreference.L_PER_100KM.name
    }
}

private fun prefersDistancePerFuel(preference: String): Boolean {
    return preference == EconomyPreference.KM_PER_L.name || preference == EconomyPreference.KM_PER_KG.name
}

private fun heroText(rate: AggregateRate?, fuel: FuelKind, preference: String): String {
    if (rate == null || fuel == FuelKind.ELECTRIC || fuel == FuelKind.HYDROGEN) return "—"
    if (prefersDistancePerFuel(preference)) {
        val unit = if (fuel == FuelKind.CNG) "km/kg" else "km/L"
        return "${displayKmPerMajor(observedFuelPerDistance(rate)).toPlainString()} $unit"
    }
    return rateText(rate, fuel)
}

private fun officialFormatted(officialPerHundred: BigDecimal, fuel: FuelKind, preference: String): String {
    if (prefersDistancePerFuel(preference)) {
        val unit = if (fuel == FuelKind.CNG) "km/kg" else "km/L"
        return "${displayKmPerMajor(officialPerHundred).toPlainString()} $unit"
    }
    val unit = if (fuel == FuelKind.CNG) "kg/100 km" else "L/100 km"
    return "${officialPerHundred.toPlainString()} $unit"
}

private fun officialPositionOf(officialPerHundred: BigDecimal, fuel: FuelKind, preference: String): Float {
    if (prefersDistancePerFuel(preference)) {
        return displayKmPerMajor(officialPerHundred).toFloat()
    }
    return officialPerHundred.toFloat()
}

private fun rateText(rate: AggregateRate, fuel: FuelKind): String {
    if (fuel == FuelKind.CNG) {
        return "${displayKgPer100Km(rate.fuel.amount, rate.distance.metres).toPlainString()} kg/100 km"
    }
    return "${displayLitresPer100Km(rate.fuel.amount, rate.distance.metres).toPlainString()} L/100 km"
}

private fun ratePositionOf(rate: AggregateRate, fuel: FuelKind, preference: String): Float {
    if (prefersDistancePerFuel(preference)) {
        return displayKmPerMajor(observedFuelPerDistance(rate)).toFloat()
    }
    val value = if (rate.fuel.unit == QuantityUnit.GRAM || fuel == FuelKind.CNG) {
        displayKgPer100Km(rate.fuel.amount, rate.distance.metres)
    } else {
        displayLitresPer100Km(rate.fuel.amount, rate.distance.metres)
    }
    return value.toFloat()
}

private fun formatDelta(
    comparable: com.tankful.android.consumption.OfficialComparison.Comparable,
    fuel: FuelKind,
): String {
    val unit = if (fuel == FuelKind.CNG) "kg/100 km" else "L/100 km"
    return "${signed(comparable.delta.toBigDecimal())} $unit · ${signed(comparable.percent.toBigDecimal())}%"
}

private fun toSpec(entity: SpecificationEntity): VehicleSpecification? {
    val fuel = fuelOrNull(entity.fuelKind) ?: return null
    val cycle = runCatching { TestCycle.valueOf(entity.testCycle) }.getOrDefault(TestCycle.OTHER)
    val measure = runCatching { MeasureKind.valueOf(entity.measureKind) }.getOrDefault(MeasureKind.UNKNOWN)
    val combined = official(entity)
    return VehicleSpecification(entity.id, entity.vehicleId, fuel, combined, cycle, measure, entity.isActive && entity.deletedAt == null)
}

private fun official(entity: SpecificationEntity): OfficialFigure? {
    val unitName = entity.combinedUnit ?: return null
    val scale = entity.combinedScale ?: return null
    val unscaled = entity.combinedUnscaled ?: return null
    val unit = runCatching { EconomyPreference.valueOf(unitName) }.getOrNull() ?: return null
    return OfficialFigure(unit, scale, unscaled)
}

private fun vehicleTitle(vehicle: com.tankful.android.ledger.VehicleRow): String {
    val nick = vehicle.nickname?.trim().orEmpty()
    if (nick.isNotEmpty()) return nick
    return "${vehicle.manufacturer} ${vehicle.model}"
}

private fun fuelOrPetrol(name: String): FuelKind = fuelOrNull(name) ?: FuelKind.PETROL

private fun fuelOrNull(name: String): FuelKind? = runCatching { FuelKind.valueOf(name) }.getOrNull()

private fun powertrainOf(name: String): Powertrain = runCatching { Powertrain.valueOf(name) }.getOrDefault(Powertrain.ICE)

fun formatMinor(currency: String, minor: Long): String {
    val scale = currencyMinorScale(currency)
    val text = BigDecimal.valueOf(minor).movePointLeft(scale).toPlainString()
    return "$text $currency"
}

fun formatSums(sums: Map<String, Long>): String {
    if (sums.isEmpty()) return "—"
    return sums.entries.joinToString(" · ") { formatMinor(it.key, it.value) }
}

private fun signed(value: BigDecimal): String {
    val plain = value.toPlainString()
    if (value.signum() > 0) return "+$plain"
    return plain
}

fun liveVehicleCount(book: Logbook): Int = book.vehicles.values.count { it.deletedAt == null }

fun refuelLabel(row: RefuelRow): String = formatMinor(row.total.currency, row.total.minorUnits)
