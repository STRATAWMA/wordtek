package com.wordtek.telegrab.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.random.Random

class HashingTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `sha256 matches the known digest of an empty file`() {
        val file = folder.newFile("empty.bin")
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            Hashing.sha256(file),
        )
    }

    @Test
    fun `sha256 matches the known digest of abc`() {
        val file = folder.newFile("abc.txt")
        file.writeText("abc")
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            Hashing.sha256(file),
        )
    }

    @Test
    fun `identical content hashes the same under different names`() {
        val a = folder.newFile("liburan.jpg")
        val b = folder.newFile("IMG_0042.jpg")
        val bytes = Random(7).nextBytes(300_000)
        a.writeBytes(bytes)
        b.writeBytes(bytes)
        assertEquals(Hashing.sha256(a), Hashing.sha256(b))
        assertEquals(Hashing.partialSignature(a), Hashing.partialSignature(b))
    }

    @Test
    fun `a single flipped byte changes the digest`() {
        val a = folder.newFile("a.bin")
        val b = folder.newFile("b.bin")
        val bytes = Random(11).nextBytes(100_000)
        a.writeBytes(bytes)
        b.writeBytes(bytes.copyOf().also { it[50_000] = (it[50_000] + 1).toByte() })
        assertNotEquals(Hashing.sha256(a), Hashing.sha256(b))
    }

    @Test
    fun `signature separates files of different length`() {
        val a = folder.newFile("short.bin")
        val b = folder.newFile("long.bin")
        a.writeBytes(ByteArray(10) { 1 })
        b.writeBytes(ByteArray(20) { 1 })
        assertNotEquals(Hashing.partialSignature(a), Hashing.partialSignature(b))
    }

    @Test
    fun `signature reads the tail so trailing differences are caught`() {
        // Same length, same first 64 KB, different last byte: a head-only
        // fingerprint would wrongly call these a match.
        val size = Hashing.SIGNATURE_CHUNK * 3
        val base = Random(3).nextBytes(size)
        val a = folder.newFile("tail-a.bin").also { it.writeBytes(base) }
        val b = folder.newFile("tail-b.bin").also {
            it.writeBytes(base.copyOf().also { copy -> copy[size - 1] = (copy[size - 1] + 1).toByte() })
        }
        assertNotEquals(Hashing.partialSignature(a), Hashing.partialSignature(b))
    }

    @Test
    fun `signature is stable across repeated calls`() {
        val file = folder.newFile("stable.bin")
        file.writeBytes(Random(5).nextBytes(200_000))
        assertEquals(Hashing.partialSignature(file), Hashing.partialSignature(file))
    }
}
