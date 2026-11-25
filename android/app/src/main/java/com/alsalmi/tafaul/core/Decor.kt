package com.alsalmi.tafaul

/** Occasion decoration set (port of App/Decor310Model.swift; filled in by core). */
/** x = centre as a fraction of the width (0..1); y = top offset in dp; w = width in dp; strip = full-width image (x/w ignored);
 *  bottom = aligned to the band's bottom (sheep/flags standing on the grid). */
data class DecorItem(val image: String, val x: Float, val y: Float, val w: Float, val sway: Boolean = false, val flip: Boolean = false,
                     val strip: Boolean = false, val bottom: Boolean = false)
data class DecorSet(
    val id: String,
    /** Band at the top of Home (images in assets/decor/<name>.png or a remote file path). */
    val band: List<DecorItem> = emptyList(),
    /** Tiled background pattern image name. */
    val pattern: String? = null,
    val patternOpacity: Float = 0.07f,
    /** Themed icons: tile id / "tab:<x>" / "row:<sf>" / "in:<sf>" → icon (Phosphor name, SF name or "img:<decor image>"). */
    val icons: Map<String, String> = emptyMap(),
    /** Band height in dp (iOS DecorSet.height). */
    val height: Float = 90f,
    /** Tint the pattern with the text colour (iOS background.tint). */
    val patternTint: Boolean = false,
) { val isEmpty get() = band.isEmpty() && pattern == null && icons.isEmpty() }
