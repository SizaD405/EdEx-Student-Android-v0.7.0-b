package ir.edex.student

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import java.util.Calendar

private const val PERSIAN_ZERO = '۰'
private const val ARABIC_ZERO = '٠'

/** Latin (and Arabic-Indic) digits -> Persian digits, for display. */
fun String.toPersianDigits(): String {
    var needs = false
    for (c in this) if (c in '0'..'9' || c in '٠'..'٩') { needs = true; break }
    if (!needs) return this
    val sb = StringBuilder(length)
    for (c in this) {
        sb.append(
            when (c) {
                in '0'..'9' -> PERSIAN_ZERO + (c - '0')
                in '٠'..'٩' -> PERSIAN_ZERO + (c - ARABIC_ZERO)
                else -> c
            }
        )
    }
    return sb.toString()
}

/** Persian / Arabic-Indic digits -> Latin digits, for storage and comparison. */
fun String.toLatinDigits(): String {
    val sb = StringBuilder(length)
    for (c in this) {
        sb.append(
            when (c) {
                in '۰'..'۹' -> '0' + (c - PERSIAN_ZERO)
                in '٠'..'٩' -> '0' + (c - ARABIC_ZERO)
                else -> c
            }
        )
    }
    return sb.toString()
}

/** Shows typed digits as Persian digits without changing the stored text. */
object PersianDigitsTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText =
        TransformedText(AnnotatedString(text.text.toPersianDigits()), OffsetMapping.Identity)
}

data class JalaliDate(val year: Int, val month: Int, val day: Int)

fun gregorianToJalali(gy: Int, gm: Int, gd: Int): JalaliDate {
    val gdm = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
    val gy2 = if (gm > 2) gy + 1 else gy
    var days = 355666 + 365 * gy + (gy2 + 3) / 4 - (gy2 + 99) / 100 + (gy2 + 399) / 400 + gd + gdm[gm - 1]
    var jy = -1595 + 33 * (days / 12053)
    days %= 12053
    jy += 4 * (days / 1461)
    days %= 1461
    if (days > 365) {
        jy += (days - 1) / 365
        days = (days - 1) % 365
    }
    val jm: Int
    val jd: Int
    if (days < 186) {
        jm = 1 + days / 31
        jd = 1 + days % 31
    } else {
        jm = 7 + (days - 186) / 30
        jd = 1 + (days - 186) % 30
    }
    return JalaliDate(jy, jm, jd)
}

/** "۱۴۰۵-۰۹-۱۳ ۱۴-۳۰" style stamp (Jalali date, 24h time), safe for file names. */
fun fileStamp(millis: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = millis }
    val j = gregorianToJalali(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
    val date = "%04d-%02d-%02d".format(j.year, j.month, j.day)
    val time = "%02d-%02d".format(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
    return "$date $time".toPersianDigits()
}
