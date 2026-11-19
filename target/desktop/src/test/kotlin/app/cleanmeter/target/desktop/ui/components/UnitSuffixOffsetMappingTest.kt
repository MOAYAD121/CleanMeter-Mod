package app.cleanmeter.target.desktop.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Regression test for the crash that used to close the settings window while
 * editing a sensor boundary:
 *
 *   OffsetMapping.transformedToOriginal returned invalid mapping:
 *   4 -> 3 is not in range of original text [0, 2]
 *
 * Compose validates every offset of the transformed text (digits + unit), so
 * the mapping must always stay inside the original digit range.
 */
class UnitSuffixOffsetMappingTest {

    private val units = listOf("", "%", "°C")

    @Test
    fun transformedOffsetsAlwaysMapInsideTheOriginalDigits() {
        for (length in 0..5) {
            val mapping = UnitSuffixOffsetMapping(length)
            for (unit in units) {
                for (transformedOffset in 0..(length + unit.length)) {
                    val original = mapping.transformedToOriginal(transformedOffset)
                    assertTrue(
                        original in 0..length,
                        "unit=$unit length=$length transformed=$transformedOffset mapped=$original",
                    )
                }
            }
        }
    }

    @Test
    fun originalOffsetsStayInsideTheTransformedText() {
        for (length in 0..5) {
            val mapping = UnitSuffixOffsetMapping(length)
            for (unit in units) {
                for (offset in -2..(length + 2)) {
                    val transformed = mapping.originalToTransformed(offset)
                    assertTrue(
                        transformed in 0..(length + unit.length),
                        "unit=$unit length=$length offset=$offset mapped=$transformed",
                    )
                }
            }
        }
    }

    @Test
    fun mappingIsMonotonicAndKeepsTheCaretOnTheDigits() {
        val mapping = UnitSuffixOffsetMapping(2) // e.g. "90"
        assertEquals(listOf(0, 1, 2), (0..2).map { mapping.originalToTransformed(it) })
        // Every offset from the start of the digits to the end of the unit
        // resolves to a digit position, never past the value.
        assertEquals(
            listOf(0, 1, 2, 2, 2),
            (0..4).map { mapping.transformedToOriginal(it) },
        )
    }
}
