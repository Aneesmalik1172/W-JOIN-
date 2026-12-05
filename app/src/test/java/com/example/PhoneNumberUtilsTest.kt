package com.example

import com.example.domain.PhoneNumberUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneNumberUtilsTest {

  @Test
  fun `valid international and local numbers normalize properly`() {
    val us = PhoneNumberUtils.validateAndNormalize("(415) 555-0199", "+1")
    assertTrue(us.isValid)
    assertEquals("+14155550199", us.normalizedNumber)
    assertEquals("+1", us.countryCode)

    val pk = PhoneNumberUtils.validateAndNormalize("0300 1234567", "+92")
    assertTrue(pk.isValid)
    assertEquals("+923001234567", pk.normalizedNumber)
    assertEquals("+92", pk.countryCode)
  }

  @Test
  fun `invalid numbers return clear error reasons`() {
    assertFalse(PhoneNumberUtils.validateAndNormalize("   ", "+92").isValid)
    assertFalse(PhoneNumberUtils.validateAndNormalize("+1234", "+92").isValid)
    assertFalse(PhoneNumberUtils.validateAndNormalize("+1415ABC9999", "+92").isValid)
  }

  @Test
  fun `bulk paste parser splits comma, newline, and space-separated numbers`() {
    val bulk =
      """
      03001234567 03017654321
      +447700900077, +14155550199
      +92 333 9876543
      """
        .trimIndent()
    val parsed = PhoneNumberUtils.parseNumbersFromText(bulk, "+92")
    assertEquals(5, parsed.size)
    assertEquals("+923001234567", parsed[0].validation.normalizedNumber)
    assertEquals("+923017654321", parsed[1].validation.normalizedNumber)
    assertEquals("+447700900077", parsed[2].validation.normalizedNumber)
    assertEquals("+14155550199", parsed[3].validation.normalizedNumber)
    assertEquals("+923339876543", parsed[4].validation.normalizedNumber)
  }
}
