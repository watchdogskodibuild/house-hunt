package com.househunt.app.data

import kotlin.math.pow

/**
 * Purchase costs in Israel. Purchase-tax brackets are the 2026 ones (frozen until January 2028);
 * VAT on lawyer/broker fees is 18%. Update here if the law changes.
 */
object Costs {
    const val VAT = 0.18
    const val BRACKETS_YEAR = 2026

    private val singleHome = listOf(
        1_978_745L to 0.0,
        2_347_040L to 0.035,
        6_055_070L to 0.05,
        20_183_565L to 0.08,
        Long.MAX_VALUE to 0.10,
    )
    private val additionalHome = listOf(
        6_055_070L to 0.08,
        Long.MAX_VALUE to 0.10,
    )

    /** Tax is charged per slice: each rate only applies to the part of the price inside its bracket. */
    fun purchaseTax(price: Long, single: Boolean): Long {
        var tax = 0.0
        var lower = 0L
        for ((upper, rate) in if (single) singleHome else additionalHome) {
            if (price <= lower) break
            tax += (minOf(price, upper) - lower) * rate
            lower = upper
        }
        return tax.toLong()
    }

    /** Monthly payment for a regular (Spitzer) mortgage. */
    fun monthlyPayment(loan: Long, ratePct: Double, years: Int): Long {
        if (loan <= 0 || years <= 0) return 0
        val n = years * 12
        val r = ratePct / 100 / 12
        if (r == 0.0) return loan / n
        return (loan * r / (1 - (1 + r).pow(-n))).toLong()
    }

    data class Breakdown(
        val price: Long,
        val tax: Long,
        val lawyer: Long,
        val broker: Long,
        val renovation: Long,
        val total: Long,
        val loan: Long,
        val ltv: Double,
        val maxLtv: Double,
        val monthly: Long,
        val equityShort: Long,
    )

    fun breakdown(price: Long, renovation: Long?, s: CostSettings): Breakdown {
        val tax = purchaseTax(price, s.singleHome)
        val lawyer = (price * s.lawyerPct / 100 * (1 + VAT)).toLong()
        val broker = (price * s.brokerPct / 100 * (1 + VAT)).toLong()
        val reno = renovation ?: 0
        val costs = tax + lawyer + broker + reno
        // Equity pays the extra costs first; what's left goes toward the price, the bank lends the rest.
        val towardPrice = (s.equity - costs).coerceAtLeast(0)
        val loan = (price - towardPrice).coerceAtLeast(0)
        val ltv = if (price > 0) loan.toDouble() / price else 0.0
        val maxLtv = if (s.singleHome) 0.75 else 0.50
        val maxLoan = (price * maxLtv).toLong()
        return Breakdown(
            price, tax, lawyer, broker, reno, price + costs, loan, ltv, maxLtv,
            monthlyPayment(loan, s.rate, s.years),
            equityShort = (loan - maxLoan).coerceAtLeast(0),
        )
    }

    /** Distance in km "as the crow flies". */
    fun distanceKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = kotlin.math.sin(dLat / 2).pow(2) +
            kotlin.math.cos(Math.toRadians(lat1)) * kotlin.math.cos(Math.toRadians(lat2)) * kotlin.math.sin(dLng / 2).pow(2)
        return 2 * r * kotlin.math.asin(kotlin.math.sqrt(a))
    }
}
