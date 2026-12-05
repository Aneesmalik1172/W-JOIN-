package com.example.domain

data class PhoneValidationResult(
  val rawInput: String,
  val normalizedNumber: String,
  val countryCode: String,
  val isValid: Boolean,
  val errorReason: String? = null,
)

data class ParsedImportRow(
  val rawInput: String,
  val label: String,
  val validation: PhoneValidationResult,
)

object PhoneNumberUtils {

  private val KNOWN_COUNTRY_CODES =
    listOf(
      "+1", "+7", "+20", "+27", "+30", "+31", "+32", "+33", "+34", "+36", "+39",
      "+40", "+41", "+43", "+44", "+45", "+46", "+47", "+48", "+49", "+51", "+52",
      "+53", "+54", "+55", "+56", "+57", "+58", "+60", "+61", "+62", "+63", "+64",
      "+65", "+66", "+81", "+82", "+84", "+86", "+90", "+91", "+92", "+93", "+94",
      "+95", "+98", "+212", "+213", "+216", "+218", "+220", "+234", "+254", "+255",
      "+256", "+260", "+263", "+351", "+352", "+353", "+354", "+358", "+380",
      "+420", "+852", "+880", "+886", "+960", "+961", "+962", "+963", "+964",
      "+965", "+966", "+967", "+968", "+970", "+971", "+972", "+973", "+974",
      "+975", "+976", "+977", "+992", "+993", "+994", "+995", "+996", "+998",
    ).sortedByDescending { it.length }

  val COMMON_COUNTRY_CODES =
    listOf(
      "+1" to "US / Canada (+1)",
      "+44" to "United Kingdom (+44)",
      "+92" to "Pakistan (+92)",
      "+91" to "India (+91)",
      "+971" to "UAE (+971)",
      "+966" to "Saudi Arabia (+966)",
      "+61" to "Australia (+61)",
      "+49" to "Germany (+49)",
      "+33" to "France (+33)",
      "+62" to "Indonesia (+62)",
      "+60" to "Malaysia (+60)",
      "+234" to "Nigeria (+234)",
      "+27" to "South Africa (+27)",
      "+55" to "Brazil (+55)",
      "+52" to "Mexico (+52)",
    )

  fun validateAndNormalize(
    rawInput: String,
    defaultCountryCode: String = "+1",
  ): PhoneValidationResult {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) {
      return PhoneValidationResult(
        rawInput = rawInput,
        normalizedNumber = "",
        countryCode = defaultCountryCode,
        isValid = false,
        errorReason = "Phone number cannot be empty",
      )
    }

    // Remove common visual separators
    var cleaned = trimmed.replace(Regex("[\\s\\-().]"), "")

    // Convert 00 international dialing prefix to +
    if (cleaned.startsWith("00")) {
      cleaned = "+" + cleaned.substring(2)
    }

    // Reject illegal characters
    if (!cleaned.matches(Regex("^\\+?[0-9]+$"))) {
      return PhoneValidationResult(
        rawInput = rawInput,
        normalizedNumber = cleaned,
        countryCode = "",
        isValid = false,
        errorReason = "Contains invalid characters (digits and + only)",
      )
    }

    // Apply default country code when international '+' is missing
    val normalized =
      if (cleaned.startsWith("+")) {
        cleaned
      } else {
        val cc =
          if (defaultCountryCode.startsWith("+")) defaultCountryCode else "+$defaultCountryCode"
        val nationalDigits = cleaned.trimStart('0')
        if (nationalDigits.isEmpty()) {
          return PhoneValidationResult(
            rawInput = rawInput,
            normalizedNumber = cleaned,
            countryCode = cc,
            isValid = false,
            errorReason = "No subscriber digits after leading zero",
          )
        }
        cc + nationalDigits
      }

    val digitsOnly = normalized.removePrefix("+")
    if (digitsOnly.length < 7) {
      return PhoneValidationResult(
        rawInput = rawInput,
        normalizedNumber = normalized,
        countryCode = extractCountryCode(normalized),
        isValid = false,
        errorReason = "Too short (minimum 7 digits with country code)",
      )
    }
    if (digitsOnly.length > 15) {
      return PhoneValidationResult(
        rawInput = rawInput,
        normalizedNumber = normalized,
        countryCode = extractCountryCode(normalized),
        isValid = false,
        errorReason = "Exceeds E.164 maximum of 15 digits",
      )
    }
    if (digitsOnly.first() == '0') {
      return PhoneValidationResult(
        rawInput = rawInput,
        normalizedNumber = normalized,
        countryCode = extractCountryCode(normalized),
        isValid = false,
        errorReason = "Country code cannot start with 0",
      )
    }

    return PhoneValidationResult(
      rawInput = rawInput,
      normalizedNumber = normalized,
      countryCode = extractCountryCode(normalized),
      isValid = true,
      errorReason = null,
    )
  }

  fun extractCountryCode(e164Number: String): String {
    if (!e164Number.startsWith("+")) return ""
    return KNOWN_COUNTRY_CODES.firstOrNull { e164Number.startsWith(it) }
      ?: e164Number.take(minOf(3, e164Number.length))
  }

  fun parseNumbersFromText(
    content: String,
    defaultCountryCode: String = "+1",
  ): List<ParsedImportRow> {
    val lines = content.lines()
    val results = mutableListOf<ParsedImportRow>()

    for (line in lines) {
      val trimmedLine = line.trim()
      if (trimmedLine.isEmpty() || trimmedLine.startsWith("#")) continue

      // Skip common CSV header rows
      val lower = trimmedLine.lowercase()
      if (
        (lower.contains("phone") || lower.contains("number") || lower.contains("mobile")) &&
          !trimmedLine.any { it.isDigit() }
      ) {
        continue
      }

      // Split CSV / TSV / semicolon-delimited columns
      val columns =
        trimmedLine
          .split(',', ';', '\t')
          .map { it.trim().trim('"', '\'') }
          .filter { it.isNotEmpty() }

      if (columns.isEmpty()) continue

      if (columns.size == 1) {
        val raw = columns[0]
        results.add(
          ParsedImportRow(
            rawInput = raw,
            label = "",
            validation = validateAndNormalize(raw, defaultCountryCode),
          )
        )
      } else {
        // Identify which column looks like a phone number vs label, or process multiple phone columns
        val phoneColumns = columns.filter { col -> col.count { it.isDigit() } >= 5 }
        val labelColumns = columns.filter { col -> col.count { it.isDigit() } < 5 }
        val inferredLabel = labelColumns.firstOrNull().orEmpty()

        if (phoneColumns.isNotEmpty()) {
          for (phoneCol in phoneColumns) {
            results.add(
              ParsedImportRow(
                rawInput = phoneCol,
                label = inferredLabel,
                validation = validateAndNormalize(phoneCol, defaultCountryCode),
              )
            )
          }
        } else {
          // Treat first column as invalid phone candidate so user sees why it failed validation
          results.add(
            ParsedImportRow(
              rawInput = columns[0],
              label = columns.getOrElse(1) { "" },
              validation = validateAndNormalize(columns[0], defaultCountryCode),
            )
          )
        }
      }
    }
    return results
  }
}
