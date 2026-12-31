package com.prabhat.djmix

import com.prabhat.djmix.library.CloudRepository
import org.junit.Assert.assertEquals
import org.junit.Test

class CloudMergeTest {
    @Test
    fun keepsKnownTitlesDropsDeletedAndListsMissing() {
        val known = mapOf("a" to "Alpha", "b" to "Beta")
        val names = listOf("a.json", "a.webm", "c.json", "c.webm", "c.vox.flac", "b.inst.flac", "d.m4a")
        val (kept, missing) = CloudRepository.merge(known, names)
        assertEquals(listOf("a" to "Alpha"), kept) // b has no index any more, stems and audio are not entries
        assertEquals(listOf("c"), missing)
    }

    @Test
    fun shareCopyIsNotAnEntryAndIsSavedUnderItsTitle() {
        assertEquals(emptyList<String>(), CloudRepository.merge(emptyMap(), listOf("a.share.m4a")).second)
        assertEquals("attachment; filename*=UTF-8''%27Gallan%27%20Full%20Song%20T-Series.m4a", CloudRepository.disposition("'Gallan' Full/Song | T-Series"))
        assertEquals("attachment; filename*=UTF-8''%E0%A4%97%E0%A4%BE%E0%A4%A8%E0%A4%BE.m4a", CloudRepository.disposition("गाना"))
        assertEquals("attachment; filename*=UTF-8''track.m4a", CloudRepository.disposition(" ?? "))
    }
}
