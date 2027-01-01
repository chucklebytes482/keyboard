package runee.`fun`.keyboard.ui.theme

import androidx.compose.ui.graphics.Color

// Token warna netral monokrom modular dari plan/brand/tokens.json
// (ekspor plan/brand/buat-aset.py --export-kotlin), sesuai plan/stddev/06-ui.md §2.
// Warna hanya didefinisikan di berkas ini; layar memakai MaterialTheme.colorScheme.

val LightPrimary = Color(0xFF111827)
val LightPrimarySoft = Color(0xFF6B7280)
val LightOnPrimary = Color(0xFFFFFFFF)
val LightBackground = Color(0xFFFFFFFF)
val LightSurface = Color(0xFFFAFAFA)
val LightSurfaceVariant = Color(0xFFF4F4F5)
val LightOutline = Color(0xFFE5E7EB)
val LightText = Color(0xFF111827)
val LightTextSecondary = Color(0xFF52525B)
val LightSuccess = Color(0xFF15803D)
val LightWarning = Color(0xFFB45309)
val LightError = Color(0xFFDC2626)

val DarkPrimary = Color(0xFFF3F4F6)
val DarkPrimarySoft = Color(0xFF9CA3AF)
val DarkOnPrimary = Color(0xFF121417)
val DarkBackground = Color(0xFF121417)
val DarkSurface = Color(0xFF181B20)
val DarkSurfaceVariant = Color(0xFF22262C)
val DarkOutline = Color(0xFF272A30)
val DarkText = Color(0xFFF3F4F6)
val DarkTextSecondary = Color(0xFF9CA3AF)
val DarkSuccess = Color(0xFF4ADE80)
val DarkWarning = Color(0xFFFBBF24)
val DarkError = Color(0xFFF87171)

// Pengecualian terdokumentasi (06-ui.md §2, sama dengan preview): kanvas papan
// ketik IME memakai lapisan netral tipis (Clean Tonal); tombol huruf/simbol tanpa kotak
// (transparan saat diam), tombol khusus memakai chip tonal lembut terpisah dari sorotan tekan.
val LightKeyboardBoard = Color(0xFFF2F2F7)
val LightKeyboardChip = Color(0xFFE4E4E9)
val LightKeyboardKeyPressed = Color(0xFFD1D1D6)
val LightKeyboardOutline = Color(0xFFE5E5EA)
val DarkKeyboardKey = Color(0xFF1E2228)
val DarkKeyboardKeyPressed = Color(0xFF4A515E)
