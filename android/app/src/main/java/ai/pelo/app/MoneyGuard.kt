package ai.pelo.app

/**
 * MoneyGuard decides whether a screen / action touches money and must be
 * confirmed by the human, even though Pelo is otherwise fully autonomous.
 *
 * Pure Kotlin (no Android imports) so it can be unit-tested.
 */
object MoneyGuard {

    // Apps where ANY final action needs confirmation.
    val sensitivePackages: Set<String> = setOf(
        // Botswana banks / wallets (extend freely)
        "bw.co.fnb", "bw.co.stanbic", "bw.co.absa", "bw.co.firstcapital",
        "com.mascom.myzaka", "com.orange.money", "com.bw.orangemoney",
        "com.bankofbotswana", "com.barclays.botswana",
        // Global payment / wallet apps
        "com.paypal.android.p2pmobile", "com.android.vending", // Play Store purchases
        "com.google.android.apps.nbu.paisa.user", "com.phonepe.app", "com.paytm.app"
    )

    // Words on screen that mean "this screen is about paying".
    val keywords: List<String> = listOf(
        "pay now", "make payment", "confirm payment", "checkout", "place order",
        "confirm order", "buy now", "subscribe", "purchase", "transfer money",
        "send money", "amount due", "order total", "grand total", "total due",
        "card number", "cvv", "enter pin", "enter your pin", "pin code",
        "pula", "bwp", "wallet"
    )

    // Amount patterns like "P 250", "P250.00", "P1,200"
    private val amountRegex = Regex("""\bP\s?\d[\d,]*(\.\d{1,2})?\b""")

    data class Screen(val packageName: String?, val text: String)

    fun isSensitivePackage(packageName: String?): Boolean =
        packageName != null && sensitivePackages.any { packageName.equals(it, ignoreCase = true) }

    fun hasPaymentKeyword(text: String): Boolean {
        val t = text.lowercase()
        return keywords.any { t.contains(it) } || amountRegex.containsMatchIn(text)
    }

    /** True -> Pelo must stop and ask the human before doing anything else. */
    fun mustConfirm(screen: Screen): Boolean =
        isSensitivePackage(screen.packageName) || hasPaymentKeyword(screen.text)

    fun reason(screen: Screen): String? = when {
        isSensitivePackage(screen.packageName) -> "Sensitive app: ${screen.packageName}"
        hasPaymentKeyword(screen.text) -> "Payment words on screen"
        else -> null
    }
}
