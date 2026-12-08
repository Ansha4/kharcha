package com.kharcha.app

/**
 * Turns a UPI app notification or a bank SMS into (amount, payee).
 * Returns null for anything that isn't money going OUT of your account.
 */
object PaymentParser {

    data class Parsed(val amount: Double, val payee: String)

    private val OPT = setOf(RegexOption.IGNORE_CASE)

    private val AMOUNT = """(?:₹|\bRs\.?|\bINR)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""".toRegex(OPT)

    // SBI style: "debited by 50.0" (no currency symbol)
    private val AMOUNT_FALLBACK = """\b(?:debited|deducted)\s+(?:by|for|with)\s+([0-9][0-9,]*(?:\.[0-9]{1,2})?)""".toRegex(OPT)

    private val DEBIT = """\b(?:debited|paid|sent|spent|transferred|withdrawn|deducted|payment of|payment to|txn of|purchase of)\b""".toRegex(OPT)

    private val IGNORE = """\b(?:received|refund|refunded|requested|requesting|payment request|collect request|otp|will be debited|will be deducted|is due|due on|due date|reminder|cashback|failed|declined|reversed|sent you|paid you|has sent|scheduled|autopay|mandate|e-mandate|emandate)\b""".toRegex(OPT)

    private val PAYEE = listOf(
        // ICICI: "...; RAPIDO credited."
        """;\s*([A-Za-z0-9][A-Za-z0-9 .&'_-]{1,40}?)\s+credited""",
        // Axis: "UPI/P2M/634112233445/ZOMATO"
        """UPI/P2[AM]/[0-9]+/([A-Za-z0-9][A-Za-z0-9.&'_-]{1,30})""",
        // "You paid Rapido ₹50", "Sent to Rahul"
        """\b(?:paid|sent|transferred)\s+(?:to\s+)?([A-Za-z][A-Za-z0-9 .&'@_-]{1,40}?)(?=\s+(?:on|via|using|from|for|ref\w*|upi|txn|avl|avbl|a/c|is|was|successful\w*|completed|done)\b|\s*(?:₹|Rs\b|INR)|[,;!?\n]|\.\s|\.$|$)""",
        // "to RAPIDO on", "at AMAZON on", "VPA rapido@ybl"
        """\b(?:to|towards|at|VPA)\s+([A-Za-z0-9][A-Za-z0-9 .&'@_-]{1,40}?)(?=\s+(?:on|via|using|from|for|ref\w*|upi|txn|avl|avbl|a/c|is|was|successful\w*|completed|done)\b|\s*(?:₹|Rs\b|INR)|[,;!?\n]|\.\s|\.$|$)""",
    ).map { it.toRegex(OPT) }

    private val STOP = setOf(
        "you", "your", "your account", "account", "bank", "beneficiary",
        "merchant", "the", "report", "dispute", "card", "upi",
    )

    fun parse(raw: String): Parsed? {
        val text = raw.replace('\n', ' ').replace(Regex("""\s+"""), " ")
        if (!DEBIT.containsMatchIn(text)) return null
        if (IGNORE.containsMatchIn(text)) return null
        val amount = amount(text) ?: return null
        if (amount <= 0.0 || amount > 10_000_000.0) return null
        return Parsed(amount, payee(text))
    }

    private fun amount(text: String): Double? {
        for (m in AMOUNT.findAll(text)) {
            val before = text.substring(maxOf(0, m.range.first - 15), m.range.first).lowercase()
            if ("bal" in before || "limit" in before || "avl" in before) continue
            m.groupValues[1].replace(",", "").toDoubleOrNull()?.let { return it }
        }
        return AMOUNT_FALLBACK.find(text)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()
    }

    private fun payee(text: String): String {
        for (rx in PAYEE) {
            for (m in rx.findAll(text)) {
                clean(m.groupValues[1])?.let { return it }
            }
        }
        return ""
    }

    private fun clean(raw: String): String? {
        var s = raw.trim().trimEnd('.', '-', '_', ' ')
        if ('@' in s) s = s.substringBefore('@')
        s = s.replace(Regex("""^(?:vpa|upi|mr|ms|mrs)\.?\s+""", RegexOption.IGNORE_CASE), "")
        s = s.replace(Regex("""[._]+"""), " ").replace(Regex("""\s+"""), " ").trim()
        if (s.length < 2) return null
        val low = s.lowercase()
        if (Regex("""^(?:rs|inr)\b""").containsMatchIn(low)) return null
        if (s.count { it.isDigit() } * 2 > s.length) return null
        if (low in STOP || low.startsWith("your ") || low.startsWith("a/c") || low.startsWith("ac ")) return null
        return s.split(' ').joinToString(" ") { w ->
            val isAllCaps = w.length > 1 && w == w.uppercase() && w.any { it.isLetter() }
            (if (isAllCaps) w.lowercase() else w).replaceFirstChar { it.uppercase() }
        }.take(32)
    }
}
