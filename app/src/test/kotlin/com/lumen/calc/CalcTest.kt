package com.lumen.calc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalcTest {
    @Test
    fun respectsOperatorPrecedence() {
        assertEquals(7.0, CalcEngine.evaluate("1+2*3", true), 1e-9)
        assertEquals(9.0, CalcEngine.evaluate("(1+2)*3", true), 1e-9)
    }

    @Test
    fun supportsFunctionsAndConstants() {
        assertEquals(1.0, CalcEngine.evaluate("sin(90)", true), 1e-9)
        assertEquals(1.0, CalcEngine.evaluate("ln(e)", true), 1e-9)
        assertEquals(2.8284271247461903, CalcEngine.evaluate("sqrt(8)", true), 1e-9)
    }

    @Test
    fun graphCurvesEndAtDomainBoundary() {
        val points = curveSegments("sqrt(1 - x^2)", -2.0, 2.0, 0.05).flatten()
        assertTrue(points.any { kotlin.math.abs(it.first - 1.0) < 1e-6 })
        assertTrue(points.any { kotlin.math.abs(it.first + 1.0) < 1e-6 })
    }

    @Test
    fun bracketExpressionsAreNormalized() {
        val y = evalFunction("abs(x)^[2/3] + sqrt(1 - x^2)", 0.5)
        val expected = Math.pow(0.5, 2.0 / 3.0) + Math.sqrt(0.75)
        assertTrue(y != null && kotlin.math.abs(y - expected) < 1e-9)
    }
}
