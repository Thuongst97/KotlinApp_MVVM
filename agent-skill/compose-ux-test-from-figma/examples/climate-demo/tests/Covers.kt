package com.example.climate.ux

/**
 * Links a test to the design items it verifies, e.g. @Covers("UI-005", "UX-001").
 * scripts/ux_coverage.py reads it to compute coverage, so only list items the test really asserts.
 */
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class Covers(vararg val ids: String)
