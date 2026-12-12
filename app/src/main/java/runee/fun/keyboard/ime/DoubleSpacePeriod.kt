package runee.`fun`.keyboard.ime

/**
 * Aturan spasi ganda -> ". ". Dipisah dari controller supaya bisa diuji tanpa Android.
 */
internal object DoubleSpacePeriod {
    /** True jika [text] tepat dua karakter: huruf/angka lalu satu spasi, mis. "a ". */
    fun isWordThenSpace(text: String?): Boolean =
        text != null && text.length == 2 && text[1] == ' ' && text[0].isLetterOrDigit()
}
