package com.yapevoz.app.domain

/**
 * Convierte montos en soles a palabras para que la voz suene natural:
 * 25.50 -> "veinticinco soles con cincuenta céntimos".
 */
object NumberToSpanish {

    private val UNITS = arrayOf(
        "cero", "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve",
        "diez", "once", "doce", "trece", "catorce", "quince", "dieciséis", "diecisiete",
        "dieciocho", "diecinueve", "veinte", "veintiuno", "veintidós", "veintitrés",
        "veinticuatro", "veinticinco", "veintiséis", "veintisiete", "veintiocho", "veintinueve"
    )

    private val TENS = arrayOf(
        "", "", "", "treinta", "cuarenta", "cincuenta", "sesenta", "setenta", "ochenta", "noventa"
    )

    private val HUNDREDS = arrayOf(
        "", "ciento", "doscientos", "trescientos", "cuatrocientos", "quinientos",
        "seiscientos", "setecientos", "ochocientos", "novecientos"
    )

    fun toWords(number: Long): String {
        require(number >= 0) { "El número no puede ser negativo" }
        return when {
            number < 30 -> UNITS[number.toInt()]
            number < 100 -> {
                val tens = (number / 10).toInt()
                val unit = (number % 10).toInt()
                if (unit == 0) TENS[tens] else "${TENS[tens]} y ${UNITS[unit]}"
            }
            number < 1_000 -> {
                val hundreds = (number / 100).toInt()
                val rest = (number % 100).toInt()
                when {
                    hundreds == 1 && rest == 0 -> "cien"
                    rest == 0 -> HUNDREDS[hundreds]
                    else -> "${HUNDREDS[hundreds]} ${toWords(rest.toLong())}"
                }
            }
            number < 1_000_000 -> {
                val thousands = number / 1_000
                val rest = number % 1_000
                val prefix = if (thousands == 1L) "mil" else "${apocopateLast(toWords(thousands))} mil"
                if (rest == 0L) prefix else "$prefix ${toWords(rest)}"
            }
            else -> {
                val millions = number / 1_000_000
                val rest = number % 1_000_000
                val prefix = if (millions == 1L) {
                    "un millón"
                } else {
                    "${apocopateLast(toWords(millions))} millones"
                }
                if (rest == 0L) prefix else "$prefix ${toWords(rest)}"
            }
        }
    }

    fun amountInWords(cents: Long): String {
        require(cents >= 0) { "El monto no puede ser negativo" }
        val soles = cents / 100
        val centimos = (cents % 100).toInt()

        val solesText = when {
            soles == 0L -> null
            soles == 1L -> "un sol"
            else -> {
                var words = apocopateLast(toWords(soles))
                if (words.endsWith("millón") || words.endsWith("millones")) {
                    words += " de"
                }
                "$words soles"
            }
        }

        val centimosText = when {
            centimos == 0 -> null
            centimos == 1 -> "un céntimo"
            else -> "${apocopateLast(toWords(centimos.toLong()))} céntimos"
        }

        return when {
            solesText != null && centimosText != null -> "$solesText con $centimosText"
            solesText != null -> solesText
            centimosText != null -> centimosText
            else -> "cero soles"
        }
    }

    /**
     * Versión corta para negocios con muchos yapeos seguidos:
     * 25.50 -> "veinticinco con cincuenta"; 10.00 -> "diez soles".
     */
    fun amountInWordsCompact(cents: Long): String {
        require(cents >= 0) { "El monto no puede ser negativo" }
        val soles = cents / 100
        val centimos = (cents % 100).toInt()

        val solesText = when {
            soles == 0L -> null
            soles == 1L -> "un sol"
            else -> "${apocopateLast(toWords(soles))} soles"
        }

        val centimosText = when {
            centimos == 0 -> null
            centimos == 1 -> "un céntimo"
            else -> "${apocopateLast(toWords(centimos.toLong()))} céntimos"
        }

        return when {
            solesText != null && centimosText != null -> {
                val solesShort = solesText.removeSuffix(" soles")
                val centimosShort = centimosText.removeSuffix(" céntimos")
                "$solesShort con $centimosShort"
            }
            solesText != null -> solesText
            centimosText != null -> centimosText
            else -> "cero soles"
        }
    }

    /** "veintiuno" -> "veintiún", "treinta y uno" -> "treinta y un". */
    fun apocopateLast(words: String): String {
        return words
            .replace(Regex("""\bveintiuno$"""), "veintiún")
            .replace(Regex("""\buno$"""), "un")
    }
}
