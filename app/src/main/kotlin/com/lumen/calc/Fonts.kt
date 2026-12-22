@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.lumen.calc

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import android.graphics.Typeface

data class FontChoice(
    val id: String,
    val name: String,
    val res: Int,
    val pixel: Boolean = false,
    val supportsChinese: Boolean = false,
    /** Variable font with a continuous `wght` axis between [weightMin] and [weightMax]. */
    val variableWeight: Boolean = false,
    val weightMin: Int = 400,
    val weightMax: Int = 400,
    /** Static multi-weight fonts: weight -> font resource. */
    val staticWeights: Map<Int, Int> = emptyMap(),
    /** Absolute path of a user-imported font file. Non-null means "user font". */
    val filePath: String? = null,
) {
    /** Every weight the font can actually show, ascending. */
    val weightOptions: List<Int>
        get() = when {
            staticWeights.isNotEmpty() -> staticWeights.keys.sorted()
            variableWeight -> (weightMin..weightMax step 100).toList()
            else -> listOf(400)
        }

    val hasWeights: Boolean get() = weightOptions.size > 1

    /** Snap a requested weight to the nearest weight this font supports. */
    fun effectiveWeight(weight: Int): Int {
        val options = weightOptions
        return options.minByOrNull { kotlin.math.abs(it - weight) } ?: 400
    }
}

val FONT_CHOICES: List<FontChoice> = listOf(
    FontChoice("system", "System", -1),
    // ---- newly added fonts ----
    FontChoice("f18", "F1.8", R.font.f18),
    FontChoice("f56", "F5.6", R.font.f56),
    FontChoice("fa1", "FA-1", R.font.fa1),
    FontChoice("hcsk", "Hooskai Chamfered Square", R.font.hooskai_chamfered_square, variableWeight = true, weightMin = 100, weightMax = 900),
    FontChoice(
        "scp", "Source Code Pro", R.font.scp_regular,
        staticWeights = mapOf(
            200 to R.font.scp_extralight,
            300 to R.font.scp_light,
            400 to R.font.scp_regular,
            500 to R.font.scp_medium,
            600 to R.font.scp_semibold,
            700 to R.font.scp_bold,
            900 to R.font.scp_black,
        ),
        weightMin = 200, weightMax = 900,
    ),
    // ---- v2.0 fonts ----
    FontChoice("josefin", "Josefin Sans", R.font.josefin_sans, variableWeight = true, weightMin = 100, weightMax = 700),
    FontChoice("jost", "Jost", R.font.jost, variableWeight = true, weightMin = 100, weightMax = 900),
    FontChoice("league", "League Spartan", R.font.league_spartan, variableWeight = true, weightMin = 100, weightMax = 900),
    FontChoice("dosis", "Dosis", R.font.dosis, variableWeight = true, weightMin = 200, weightMax = 800),
    FontChoice("poiret", "Poiret One", R.font.poiret_one),
    FontChoice("italiana", "Italiana", R.font.italiana),
    FontChoice("abel", "Abel", R.font.abel),
    FontChoice("kelly", "Kelly Slab", R.font.kelly_slab),
    FontChoice("stalinist", "Stalinist One", R.font.stalinist_one),
    FontChoice("nova", "Nova Mono", R.font.nova_mono),
    FontChoice("rationale", "Rationale", R.font.rationale),
    FontChoice(
        "kode", "Kode Mono", R.font.kode_mono_regular,
        staticWeights = mapOf(
            400 to R.font.kode_mono_regular,
            500 to R.font.kode_mono_medium,
            600 to R.font.kode_mono_semibold,
            700 to R.font.kode_mono_bold,
        ),
        weightMin = 400, weightMax = 700,
    ),
    FontChoice("wire", "Wire One", R.font.wire_one),
    FontChoice(
        "turret", "Turret Road", R.font.turret_road_regular,
        staticWeights = mapOf(
            200 to R.font.turret_road_extralight,
            300 to R.font.turret_road_light,
            400 to R.font.turret_road_regular,
            500 to R.font.turret_road_medium,
            700 to R.font.turret_road_bold,
            800 to R.font.turret_road_extrabold,
        ),
        weightMin = 200, weightMax = 800,
    ),
    FontChoice("zlabs_pixel", "Z Labs Pixel 12px", R.font.zlabs_pixel_12, pixel = true, supportsChinese = true),
    FontChoice("zlabs_round16", "Z Labs RoundPix 16px", R.font.zlabs_roundpix_16, pixel = true, supportsChinese = true),
    FontChoice("zlabs_round12", "Z Labs RoundPix 12px", R.font.zlabs_roundpix_12, pixel = true, supportsChinese = true),
    FontChoice("terrarum", "Terrarum Sans Bitmap", R.font.terrarum_sans_bitmap, pixel = true, supportsChinese = true),
    FontChoice("mno16", "Mno16", R.font.mno16, pixel = true),
    FontChoice("micro5", "Micro 5", R.font.micro5, pixel = true),
)

@Composable
fun fontFamilyOf(choice: FontChoice, weight: Int = 400): FontFamily =
    remember(choice.id, weight) { buildFontFamily(choice, weight) }

private fun buildFontFamily(choice: FontChoice, weight: Int): FontFamily {
    choice.filePath?.let { path ->
        val typeface = runCatching { Typeface.createFromFile(path) }.getOrNull()
        if (typeface != null) return FontFamily(typeface)
    }
    if (choice.res == -1) return FontFamily.SansSerif

    if (choice.staticWeights.isNotEmpty()) {
        return FontFamily(
            choice.staticWeights.entries.sortedBy { it.key }.map { (w, res) ->
                Font(res, weight = FontWeight(w))
            }
        )
    }

    if (choice.variableWeight) {
        val base = choice.effectiveWeight(weight)
        val needed = listOf(base - 100, base, base + 100)
            .map { choice.effectiveWeight(it) }
            .distinct()
            .sorted()
        return FontFamily(
            needed.map { w ->
                Font(
                    resId = choice.res,
                    weight = FontWeight(w),
                    variationSettings = FontVariation.Settings(FontVariation.weight(w)),
                )
            }
        )
    }

    return FontFamily(Font(choice.res))
}
