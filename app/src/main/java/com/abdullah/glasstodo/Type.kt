package com.abdullah.glasstodo

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/** Urbanist (variable) للحروف اللاتينية والأرقام، و IBM Plex Sans Arabic للعربي لأن Urbanist مفيهوش حروف عربية. */
@OptIn(ExperimentalTextApi::class)
private fun urb(w: Int) = Font(
    R.font.urbanist,
    weight = FontWeight(w),
    variationSettings = FontVariation.Settings(FontVariation.weight(w)),
)

val UrbanistFamily = FontFamily(urb(300), urb(400), urb(500), urb(600), urb(700))
val PlexArabicFamily = FontFamily(
    Font(R.font.plex_arabic_regular, FontWeight.Normal),
    Font(R.font.plex_arabic_medium, FontWeight.Medium),
    Font(R.font.plex_arabic_medium, FontWeight.SemiBold),
    Font(R.font.plex_arabic_medium, FontWeight.Bold),
    Font(R.font.plex_arabic_regular, FontWeight.Light),
)

/** خط العلامة اللاتيني (Caveat): للاسم بس، مش للنصوص. */
@OptIn(ExperimentalTextApi::class)
private fun cav(w: Int) = Font(
    R.font.caveat,
    weight = FontWeight(w),
    variationSettings = FontVariation.Settings(FontVariation.weight(w)),
)

val CaveatFamily = FontFamily(cav(400), cav(600), cav(700))

/** خط العلامة العربي (Aref Ruqaa)، لو الاسم اتعرض بحروف عربية. */
val RuqaaFamily = FontFamily(
    Font(R.font.aref_ruqaa, FontWeight.Normal),
    Font(R.font.aref_ruqaa_bold, FontWeight.Bold),
)

/** الاسم: Caveat للاتيني و Aref Ruqaa للعربي، وبنفس المقاس في كل مكان. */
fun TextStyle.wordmark(s: String): TextStyle =
    if (hasArabic(s)) copy(fontFamily = RuqaaFamily, letterSpacing = 0.sp) else copy(fontFamily = CaveatFamily)

@Composable
fun wordmarkStyle(): TextStyle =
    MaterialTheme.typography.headlineMedium.copy(fontSize = 36.sp).wordmark("Tend")

fun hasArabic(s: String) = s.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' }

/** بتختار الخط حسب لغة النص، والعربي بياخد letterSpacing صفر وارتفاع سطر أكبر. */
fun TextStyle.forText(s: String): TextStyle =
    if (hasArabic(s)) copy(
        fontFamily = PlexArabicFamily,
        letterSpacing = 0.sp,
        lineHeight = (fontSize.value * 1.5f).sp,
    ) else copy(fontFamily = UrbanistFamily)

/**
 * أرقام بعرض ثابت. كل عدّاد وكل مدة بتتغيّر لازم تستخدمها، وإلا الرقم بيتزحزح
 * sideways كل ثانية والنص اللي جنبه بيرقص معاه.
 */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

fun tactoTypography(): Typography {
    fun st(size: Int, w: Int, ls: Float = 0f) =
        TextStyle(fontFamily = UrbanistFamily, fontWeight = FontWeight(w), fontSize = size.sp, letterSpacing = ls.sp)
    val d = Typography()
    return d.copy(
        displayLarge = st(57, 300), displayMedium = st(45, 300), displaySmall = st(36, 300),
        headlineLarge = st(32, 400), headlineMedium = st(28, 400), headlineSmall = st(24, 500),
        titleLarge = st(22, 600), titleMedium = st(16, 600), titleSmall = st(14, 600),
        bodyLarge = st(16, 400), bodyMedium = st(14, 400), bodySmall = st(12, 400),
        labelLarge = st(14, 500), labelMedium = st(12, 500), labelSmall = st(10, 500),
    )
}
