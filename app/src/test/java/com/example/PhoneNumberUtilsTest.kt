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

    val pk = PhoneNumberUtils.validateAndNormalize("0092 300 1234567", "+1")
    assertTrue(pk.isValid)
    assertEquals("+923001234567", pk.normalizedNumber)
    assertEquals("+92", pk.countryCode)
  }

  @Test
  fun `invalid numbers return clear error reasons`() {
    val empty = PhoneNumberUtils.validateAndNormalize("   ", "+1")
    assertFalse(empty.isValid)

    val short = PhoneNumberUtils.validateAndNormalize("+1234", "+1")
    assertFalse(short.isValid)

    val letters = PhoneNumberUtils.validateAndNormalize("+1415ABC9999", "+1")
    assertFalse(letters.isValid)
  }

  @Test
  fun `csv parser skips header and separates labels`() {
    val csv =
      """
      name,phone
      Sara,+447700900077
      Omar,03001234567
      """
        .trimIndent()
    val parsed = PhoneNumberUtils.parseNumbersFromText(csv, "+92")
    assertEquals(2, parsed.size)
    assertEquals("Sara", parsed[0].label)
    assertEquals("+447700900077", parsed[0].validation.normalizedNumber)
    assertEquals("Omar", parsed[1].label)
    assertEquals("+923001234567", parsed[1].validation.normalizedNumber)
  }
}
