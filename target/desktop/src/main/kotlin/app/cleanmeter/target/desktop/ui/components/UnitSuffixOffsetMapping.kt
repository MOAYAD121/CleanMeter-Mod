package app.cleanmeter.target.desktop.ui.components

import androidx.compose.ui.text.input.OffsetMapping

/**
 * Offset mapping for the boundary text fields, which draw a unit suffix ("%",
 * "°C") after the editable digits.
 *
 * The suffix is decoration only, so both directions are clamped to the digits
 * actually present. Without the clamp Compose asked for the offset *after* the
 * unit (for example 4 when the field held "90"), the mapping answered 3, and
 * the text field crashed with:
 *
 *   OffsetMapping.transformedToOriginal returned invalid mapping:
 *   4 -> 3 is not in range of original text [0, 2]
 */
internal class UnitSuffixOffsetMapping(private val originalLength: Int) : OffsetMapping {

    override fun originalToTransformed(offset: Int): Int = offset.coerceIn(0, originalLength)

    override fun transformedToOriginal(offset: Int): Int = offset.coerceIn(0, originalLength)
}
