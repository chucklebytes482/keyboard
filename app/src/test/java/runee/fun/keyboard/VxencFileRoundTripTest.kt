package runee.`fun`.keyboard

import runee.`fun`.keyboard.data.BackupCodec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VxencFileRoundTripTest {
    private val password = "uji-berkas-🔒".toByteArray()

    @Test fun roundTripsEdgeSizesAndBinaryContent() {
        val random = Random(42)
        for (size in listOf(0, 1, 65_535, 65_536, 65_537, 200_000)) {
            val plain = ByteArray(size).also(random::nextBytes)
            val file = BackupCodec.encodeBytes(plain, password)
            assertEquals("ukuran $size", 128 + size + ((size + 65_535) / 65_536) * 16, file.size)
            assertEquals("VXENC", file.copyOfRange(0, 5).decodeToString())
            val back = BackupCodec.decodeBytes(file, password)
            assertArrayEquals("isi $size", plain, back)
            back.fill(0)
        }
    }

    @Test fun freshSaltAndFileIdPerEncryption() {
        val plain = "sama".toByteArray()
        val first = BackupCodec.encodeBytes(plain, password)
        val second = BackupCodec.encodeBytes(plain, password)
        assertFalse(first.contentEquals(second))
        assertArrayEquals(plain, BackupCodec.decodeBytes(second, password))
    }

    @Test fun textPathStillRoundTrips() {
        val json = "{\"kata\":\"Γ 🔒\"}"
        assertEquals(json, BackupCodec.decode(BackupCodec.encode(json, password), password))
    }
}
