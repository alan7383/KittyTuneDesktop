package com.alananasss.kittytune.data.drm

import com.sun.jna.Memory
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.PointerByReference
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** The CDM is unloaded when nothing uses it, and never under a track that is playing. */
class NativeWidevineIdleTest {
    private class FakeBridge : NativeWidevineCdm.WidevineBridge {
        val open = ArrayList<Pointer>()
        var created = 0
        var refuse = false

        fun newInstance(): Pointer = Memory(8).also { open += it; created++ }

        override fun ktwv_create(cdmPath: String, err: ByteArray, errLen: Int): Pointer? {
            if (!refuse) return newInstance()
            "gone".toByteArray().copyInto(err)
            return null
        }

        override fun ktwv_destroy(handle: Pointer) = check(open.remove(handle)) { "destroyed twice" }
        override fun ktwv_reset_session(handle: Pointer) = check(handle in open) { "used after it was destroyed" }

        override fun ktwv_license_request(
            handle: Pointer, pssh: ByteArray, psshLen: Int, out: PointerByReference, outLen: IntByReference,
            err: ByteArray, errLen: Int,
        ): Int = answer(handle, pssh, out, outLen)

        override fun ktwv_provide_license(handle: Pointer, license: ByteArray, licenseLen: Int, err: ByteArray, errLen: Int): Int {
            check(handle in open)
            return 1
        }

        override fun ktwv_decrypt(
            handle: Pointer, data: ByteArray, dataLen: Int, iv: ByteArray, ivLen: Int, subsamples: IntArray?,
            subsampleCount: Int, keyId: ByteArray, keyIdLen: Int, out: PointerByReference, outLen: IntByReference,
            err: ByteArray, errLen: Int,
        ): Int = answer(handle, data, out, outLen)

        private fun answer(handle: Pointer, bytes: ByteArray, out: PointerByReference, outLen: IntByReference): Int {
            check(handle in open) { "used after it was destroyed" }
            out.value = Memory(bytes.size.toLong()).also { it.write(0, bytes, 0, bytes.size); kept += it }
            outLen.value = bytes.size
            return 1
        }

        private val kept = ArrayList<Pointer>()
        override fun ktwv_free(pointer: Pointer) {}
    }

    private val bridge = FakeBridge()
    private val cdm = NativeWidevineCdm(bridge, bridge.newInstance(), "/cdm", "test")
    private val bytes = byteArrayOf(1, 2, 3)

    @Test
    fun `an instance nothing uses is closed, and comes back with the next track`() {
        cdm.putAway()
        assertEquals(0, bridge.open.size)
        val session = cdm.openSession(bytes)
        assertEquals(2, bridge.created)
        assertContentEquals(bytes, session.licenseRequest())
    }

    @Test
    fun `it stays open while a track is using it`() {
        val session = cdm.openSession(bytes)
        cdm.putAway()
        assertEquals(1, bridge.open.size)
        assertContentEquals(bytes, session.decryptSample(bytes, bytes, emptyList()))
        session.close()
        cdm.putAway()
        assertEquals(0, bridge.open.size)
    }

    @Test
    fun `closing an older session does not close the one in use`() {
        val first = cdm.openSession(bytes)
        val second = cdm.openSession(bytes)
        first.close()
        cdm.putAway()
        assertContentEquals(bytes, second.decryptSample(bytes, bytes, emptyList()))
    }

    @Test
    fun `a session kept after its instance was closed fails instead of reaching it`() {
        val session = cdm.openSession(bytes)
        session.close()
        cdm.putAway()
        assertFailsWith<DrmLicenseException> { session.decryptSample(bytes, bytes, emptyList()) }
        assertFailsWith<DrmLicenseException> { session.licenseRequest() }
    }

    @Test
    fun `a module that cannot be opened again says why, and is tried again later`() {
        cdm.putAway()
        bridge.refuse = true
        assertEquals("could not open Widevine again: gone", assertFailsWith<DrmUnavailableException> { cdm.openSession(bytes) }.message)
        bridge.refuse = false
        assertContentEquals(bytes, cdm.openSession(bytes).licenseRequest())
    }

    @Test
    fun `releasing it for good happens once`() {
        cdm.putAway()
        cdm.openSession(bytes)
        cdm.close()
        cdm.close()
        cdm.putAway()
        assertEquals(0, bridge.open.size)
        assertFailsWith<IllegalStateException> { cdm.openSession(bytes) }
    }
}
