package com.example.math

/**
 * Converts common handwritten/Unicode math glyphs into a predictable CAS input form.
 * This is lexical normalization only, not a parser or solver.
 */
object MathInputNormalizer {
    const val MAX_INPUT_LENGTH = 512

    private val superscriptDigits = mapOf(
        '⁰' to '0', '¹' to '1', '²' to '2', '³' to '3', '⁴' to '4',
        '⁵' to '5', '⁶' to '6', '⁷' to '7', '⁸' to '8', '⁹' to '9',
    )

    fun normalize(input: String): String {
        require(input.length <= MAX_INPUT_LENGTH) {
            "Math input exceeds the $MAX_INPUT_LENGTH character limit."
        }
        require(input.none { it.isISOControl() && it != '\n' && it != '\t' }) {
            "Math input contains unsupported control characters."
        }

        val source = input.trim()
        require(source.isNotEmpty()) { "Math input is empty." }

        val output = StringBuilder(source.length + 8)
        var inSuperscript = false
        source.forEach { char ->
            val superscriptDigit = superscriptDigits[char]
            when {
                superscriptDigit != null -> {
                    if (!inSuperscript) output.append('^')
                    output.append(superscriptDigit)
                    inSuperscript = true
                }
                char == '⁻' -> {
                    if (!inSuperscript) output.append("^-") else output.append('-')
                    inSuperscript = true
                }
                else -> {
                    inSuperscript = false
                    output.append(
                        when (char) {
                            '×', '·', '⋅', '✕', '✖', '∗' -> '*'
                            '÷', '∶', '⁄' -> '/'
                            '−', '–', '—' -> '-'
                            '[', '{' -> '('
                            ']', '}' -> ')'
                            'π' -> "pi"
                            '√' -> "sqrt"
                            '∛' -> "cbrt"
                            '≤' -> "<="
                            '≥' -> ">="
                            '≠' -> "!="
                            '∠' -> "angle "
                            else -> char.toString()
                        }
                    )
                }
            }
        }
        return output.toString()
    }
}
