package com.yapevoz.app.domain

/**
 * Analiza el texto de una notificación de Yape y extrae nombre + monto.
 *
 * Formatos soportados (entre otros):
 *  - "Recibiste S/ 25.50 de Juan Pérez"
 *  - "¡Yapeo recibido! María García te yapeó S/ 10"
 *  - "Recibiste un yapeo de José Luis por S/ 8.00"
 *  - "Pago recibido de Rosa Quispe S/ 30"
 *
 * No acepta avisos de dinero enviado, errores, ni notificaciones sin monto.
 */
object YapeParser {

    private val AMOUNT_REGEX = Regex(
        """(?:s\s*/\.?\s*)(\d[\d.,]*)|(\d[\d.,]*)\s*(?:soles|sol\b)"""
    )

    private val INCOMING_REGEX = Regex(
        """(?:recibiste|recibi\b|yapeo recibido|te yapeo|te yapearon|te envio|te transfirio|""" +
            """te deposito|pago recibido|abono recibido|deposito recibido|ingreso recibido|""" +
            """transferencia recibida|te llego|cobro exitoso|cobraste|abono de)"""
    )

    private val OUTGOING_MARKERS = listOf(
        "yapeaste", "enviaste", "pagaste", "transferiste", "recargaste",
        "retiraste", "solicitaste", "compartiste", "devolviste", "rechazaste"
    )

    private val ERROR_MARKERS = listOf(
        "no se pudo", "error", "fallido", "rechazado", "anulado",
        "pendiente", "saldo insuficiente", "intenta nuevamente"
    )

    private val NAME_PATTERNS = listOf(
        Regex(
            """recib(?:i|iste)\s+(?:un\s+)?(?:yapeo\s+)?(?:de\s+)?(?:s\s*/\.?\s*)?""" +
                """\d[\d.,]*\s*(?:soles?|sol)?\s+de\s+([^\n,;|]{2,70})"""
        ),
        Regex(
            """(?:yapeo|pago|deposito|abono|transferencia|ingreso|cobro)""" +
                """(?:\s+recibido)?\s+de\s+([^\n,;|]{2,70})"""
        ),
        Regex(
            """([^\n,;|]{2,70}?)\s+te\s+(?:yapeo|envio|transfirio|deposito|hizo\s+un\s+yapeo)"""
        ),
        Regex(
            """([^\n,;|]{2,70}?)\s+me\s+(?:yapeo|envio|transfirio|deposito)"""
        ),
        Regex(
            """te\s+(?:yapeo|yapearon|envio|enviaron|transfirio|transfirieron|""" +
                """deposito|depositaron|mando|mandaron)\s+([^\n,;|]{2,70})"""
        ),
        Regex(
            """(?:cliente|remitente|emisor|pagador|nombre)\s*:?\s*([^\n,;|]{2,70})"""
        ),
        Regex("""\bde\s+([^\n,;|]{2,70})""")
    )

    private val TRAILING_NOISE = Regex(
        """\s+(?:por|con|soles?|centimos?|yapeo|yape|bcp|fecha|hora|comercio|cuenta|""" +
            """operacion|nro|numero|tarjeta|saldo|monto|total)\b.*$""",
        RegexOption.IGNORE_CASE
    )

    private val LEADING_NOISE = Regex(
        """^(?:de|del|por|para)\s+""",
        RegexOption.IGNORE_CASE
    )

    /** Quita la frase inicial ("¡Yapeo recibido!", "Pago exitoso") antes del nombre. */
    private val LEADING_CLAUSE = Regex(
        """^(?:yapeo|yape|pago|abono|deposito|transferencia|ingreso|cobro)""" +
            """(?:\s+(?:recibido|exitoso|confirmado|realizado))?\s+""",
        RegexOption.IGNORE_CASE
    )

    private val RESERVED_TOKENS = setOf(
        "yape", "yapeo", "cliente", "comercio", "banco", "bcp", "operacion",
        "transaccion", "fecha", "hora", "cuenta", "tarjeta", "saldo", "monto",
        "total", "nombre", "remitente", "emisor", "pagador", "recibo",
        "comprobante", "notificacion", "aplicacion", "app"
    )

    private val LOWERCASE_PARTICLES = setOf(
        "de", "del", "la", "las", "los", "y", "e", "da", "das", "dos", "van", "von", "di", "du"
    )

    private val ACCENT_MAP: Map<Char, Char> = buildMap {
        listOf(
            "áàäâãÁÀÄÂÃ" to 'a',
            "éèëêÉÈËÊ" to 'e',
            "íìïîÍÌÏÎ" to 'i',
            "óòöôõÓÒÖÔÕ" to 'o',
            "úùüûÚÙÜÛ" to 'u',
            "ñÑ" to 'n',
            "çÇ" to 'c',
            "ýÿÝŸ" to 'y'
        ).forEach { (chars, base) ->
            chars.forEach { put(it, base) }
        }
    }

    fun parse(text: String): List<DetectedPayment> {
        if (text.isBlank()) return emptyList()

        val flat = text
            .replace(Regex("""[\r\n]+"""), " ")
            .replace(Regex("""[ \t]+"""), " ")
            .trim()
        if (flat.isBlank()) return emptyList()

        val normalizedFlat = normalize(flat)
        if (!INCOMING_REGEX.containsMatchIn(normalizedFlat)) return emptyList()
        if (OUTGOING_MARKERS.any { normalizedFlat.contains(it) }) return emptyList()
        if (ERROR_MARKERS.any { normalizedFlat.contains(it) }) return emptyList()

        val amountMatches = findAmounts(normalizedFlat)
        if (amountMatches.isEmpty()) return emptyList()

        // Yape suele repetir el mismo monto en text y bigText; si todos los montos
        // son iguales se interpreta como un solo pago para no avisar dos veces.
        if (amountMatches.map { it.cents }.distinct().size == 1) {
            return parseSingle(flat)?.let { listOf(it) } ?: emptyList()
        }

        val results = LinkedHashMap<String, DetectedPayment>()
        for (line in text.split(Regex("""\r?\n"""))) {
            val cleanedLine = line.trim()
            if (cleanedLine.isEmpty()) continue
            val payment = parseSingle(cleanedLine) ?: continue
            val key = "${normalize(payment.senderName.orEmpty()).trim()}|${payment.amountCents}"
            if (!results.containsKey(key)) results[key] = payment
        }

        if (results.isEmpty()) {
            parseSingle(flat)?.let { payment ->
                val key = "${normalize(payment.senderName.orEmpty()).trim()}|${payment.amountCents}"
                results[key] = payment
            }
        }

        return results.values.toList()
    }

    private fun parseSingle(original: String): DetectedPayment? {
        val normalized = normalize(original)
        if (normalized.isBlank()) return null
        if (!INCOMING_REGEX.containsMatchIn(normalized)) return null
        if (OUTGOING_MARKERS.any { normalized.contains(it) }) return null
        if (ERROR_MARKERS.any { normalized.contains(it) }) return null

        val amount = findAmounts(normalized).firstOrNull() ?: return null
        val name = findName(original, normalized)
        return DetectedPayment(name, amount.cents, original.trim())
    }

    private data class AmountMatch(val cents: Long, val range: IntRange)

    private fun findAmounts(normalized: String): List<AmountMatch> {
        val matches = mutableListOf<AmountMatch>()
        for (match in AMOUNT_REGEX.findAll(normalized)) {
            val raw = (match.groups[1]?.value ?: match.groups[2]?.value) ?: continue
            val cents = parseAmountToCents(raw) ?: continue
            matches.add(AmountMatch(cents, match.range))
        }
        return matches
    }

    private fun parseAmountToCents(raw: String): Long? {
        var value = raw.trim().trim('.', ',', ';', ':')
        value = value.replace(" ", "")
        if (value.isEmpty()) return null
        if (value.any { !it.isDigit() && it != '.' && it != ',' }) return null

        val lastComma = value.lastIndexOf(',')
        val lastDot = value.lastIndexOf('.')
        val lastSeparator = maxOf(lastComma, lastDot)

        val normalized = when {
            lastComma >= 0 && lastDot >= 0 -> {
                val decimalSeparator = if (lastComma > lastDot) ',' else '.'
                val thousandsSeparator = if (decimalSeparator == ',') '.' else ','
                value
                    .replace(thousandsSeparator.toString(), "")
                    .replace(decimalSeparator, '.')
            }
            lastSeparator >= 0 -> {
                val digitsAfter = value.length - lastSeparator - 1
                val separator = value[lastSeparator]
                if (digitsAfter in 1..2) {
                    value.replace(separator, '.')
                } else {
                    value.replace(separator.toString(), "")
                }
            }
            else -> value
        }

        val parts = normalized.split('.')
        if (parts.size > 2) return null
        val wholePart = parts[0].ifEmpty { "0" }
        val fractionPart = parts.getOrNull(1).orEmpty()

        if (wholePart.any { !it.isDigit() }) return null
        if (fractionPart.any { !it.isDigit() }) return null
        if (wholePart.length > 8) return null

        val whole = wholePart.toLongOrNull() ?: return null
        val fraction = (fractionPart + "00").take(2).toLongOrNull() ?: return null
        val cents = whole * 100 + fraction

        if (cents <= 0 || cents > 99_999_999) return null
        return cents
    }

    private fun findName(original: String, normalized: String): String? {
        for (pattern in NAME_PATTERNS) {
            val match = pattern.find(normalized) ?: continue
            val group = match.groups[1] ?: continue
            val candidate = original.substring(group.range.first, group.range.last + 1)
            val cleaned = cleanName(candidate)
            if (cleaned != null) return cleaned
        }
        return null
    }

    private fun cleanName(raw: String): String? {
        var value = raw.trim()
        if (value.isEmpty()) return null

        value = value.replace(
            Regex("""\b(?:s\s*/\.?)\s*\d[\d.,]*""", RegexOption.IGNORE_CASE),
            " "
        )

        value = value.replace(Regex("""[^\p{L}\p{M}\s.'’\-]"""), " ").trim()
        value = LEADING_NOISE.replace(value, "")
        value = LEADING_CLAUSE.replace(value, "").trim()
        value = value.replace(TRAILING_NOISE, "")
        value = value.replace(Regex("""\s+"""), " ").trim()
        value = value.trim('.', ',', ';', ':', '-', '\'', '’')

        if (value.length !in 2..45) return null

        val plain = normalize(value).trim()
        val tokens = plain.split(' ').filter { it.isNotEmpty() }
        if (tokens.isEmpty() || tokens.size > 6) return null
        if (tokens.any { it in RESERVED_TOKENS }) return null

        return titleCase(value)
    }

    private fun titleCase(input: String): String {
        return input
            .split(' ')
            .filter { it.isNotBlank() }
            .mapIndexed { index, word ->
                val lower = word.lowercase()
                when {
                    index > 0 && lower in LOWERCASE_PARTICLES -> lower
                    word.all { !it.isLetter() } -> word
                    word == word.uppercase() -> word.lowercase().replaceFirstChar { it.titlecase() }
                    else -> word.replaceFirstChar { it.titlecase() }
                }
            }
            .joinToString(" ")
    }

    /** Pasa a minúsculas y quita tildes conservando exactamente la longitud del texto. */
    private fun normalize(text: String): String {
        val builder = StringBuilder(text.length)
        for (char in text) {
            val mapped = when {
                ACCENT_MAP.containsKey(char) -> ACCENT_MAP.getValue(char)
                char == '\u00A0' -> ' '
                else -> char
            }
            builder.append(mapped.lowercaseChar())
        }
        return builder.toString()
    }
}
