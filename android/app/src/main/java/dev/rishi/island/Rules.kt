package dev.rishi.island

// Pure decisions (no Android imports) so they run in plain JVM unit tests.

enum class Kind { LIVE, MESSAGE, POP, NONE }

const val HOLD_MS = 12_000L  // expanded island minimises after this long untouched
const val POP_MS = 2_500L    // short pop-ups (likes, payments, "delivered")
const val MORPH_MS = 450L

val MESSENGERS = setOf(
    "com.whatsapp", "com.whatsapp.w4b", "org.thoughtcrime.securesms", "org.telegram.messenger",
    "com.google.android.apps.messaging", "com.samsung.android.messaging", "com.openai.chatgpt",
)
val DELIVERY = setOf("com.application.zomato", "in.swiggy.android", "com.zeptoconsumerapp", "com.grofers.customerapp")
private val LIVE_CATEGORIES = setOf("call", "navigation", "progress", "stopwatch", "alarm")

fun kindOf(pkg: String, category: String?, ongoing: Boolean, hasProgress: Boolean, hasChrono: Boolean) = when {
    category == "transport" -> Kind.NONE // music is read from its media session instead
    ongoing && (hasProgress || hasChrono || category in LIVE_CATEGORIES || pkg in DELIVERY) -> Kind.LIVE
    ongoing -> Kind.NONE // persistent system notices (USB, battery saver) are not activities
    category == "msg" || pkg in MESSENGERS -> Kind.MESSAGE // Instagram DMs arrive as category "msg"
    else -> Kind.POP
}

private val MINUTES = Regex("""(\d+)\s*(?:mins?|minutes?)\b""", RegexOption.IGNORE_CASE)
fun eta(text: CharSequence) = MINUTES.find(text)?.let { "${it.groupValues[1]} min" }

// Long messages stay open longer so they can be read in full.
fun holdMs(text: CharSequence) = (4_000 + text.length * 50L).coerceIn(6_000L, 14_000L)

private val ACCENTS = mapOf(
    "com.spotify.music" to 0xFF1ED760, "com.apple.android.music" to 0xFFFA2D48,
    "com.whatsapp" to 0xFF30D158, "org.thoughtcrime.securesms" to 0xFF3A76F0,
    "com.instagram.android" to 0xFFFF2D78, "com.google.android.apps.nbu.paisa.user" to 0xFF0A84FF,
    "com.application.zomato" to 0xFFFF453A, "in.swiggy.android" to 0xFFFF9F0A,
    "com.zeptoconsumerapp" to 0xFFBF5AF2, "com.grofers.customerapp" to 0xFFFFD60A,
    "com.android.vending" to 0xFF0A84FF, "com.openai.chatgpt" to 0xFF63E6BE,
)
private const val BLACK = 0xFF000000.toInt()
private const val WHITE = 0xFFFFFFFF.toInt()

fun accent(pkg: String, appColor: Int): Int =
    ACCENTS[pkg]?.toInt() ?: if (appColor != 0 && appColor != BLACK) appColor else WHITE
