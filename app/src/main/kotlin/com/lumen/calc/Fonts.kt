package com.lumen.calc

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily

data class FontChoice(
    val id: String,
    val name: String,
    val res: Int,
    val pixel: Boolean = false,
    val supportsChinese: Boolean = false,
)

val FONT_CHOICES: List<FontChoice> = listOf(
    FontChoice("system", "System", -1),
    FontChoice("josefin", "Josefin Sans", R.font.josefin_sans),
    FontChoice("jost", "Jost", R.font.jost),
    FontChoice("league", "League Spartan", R.font.league_spartan),
    FontChoice("dosis", "Dosis", R.font.dosis),
    FontChoice("poiret", "Poiret One", R.font.poiret_one),
    FontChoice("italiana", "Italiana", R.font.italiana),
    FontChoice("abel", "Abel", R.font.abel),
    FontChoice("kelly", "Kelly Slab", R.font.kelly_slab),
    FontChoice("stalinist", "Stalinist One", R.font.stalinist_one),
    FontChoice("nova", "Nova Mono", R.font.nova_mono),
    FontChoice("rationale", "Rationale", R.font.rationale),
    FontChoice("kode", "Kode Mono", R.font.kode_mono),
    FontChoice("wire", "Wire One", R.font.wire_one),
    FontChoice("turret", "Turret Road", R.font.turret_road),
    FontChoice("zlabs_pixel", "Z Labs Pixel 12px", R.font.zlabs_pixel_12, pixel = true, supportsChinese = true),
    FontChoice("zlabs_round16", "Z Labs RoundPix 16px", R.font.zlabs_roundpix_16, pixel = true, supportsChinese = true),
    FontChoice("zlabs_round12", "Z Labs RoundPix 12px", R.font.zlabs_roundpix_12, pixel = true, supportsChinese = true),
    FontChoice("terrarum", "Terrarum Sans Bitmap", R.font.terrarum_sans_bitmap, pixel = true, supportsChinese = true),
    FontChoice("mno16", "Mno16", R.font.mno16, pixel = true),
    FontChoice("micro5", "Micro 5", R.font.micro5, pixel = true),
)

@Composable
fun fontFamilyOf(choice: FontChoice): FontFamily =
    remember(choice.id) {
        if (choice.res == -1) FontFamily.SansSerif
        else FontFamily(Font(choice.res))
    }
