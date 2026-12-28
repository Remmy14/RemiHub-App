package com.alex.remihub.challenges

import org.junit.Assert.assertEquals
import org.junit.Test

class ChallengePhotoSelectionTest {
    @Test fun pickerCancellationKeepsEarlierSelectionAndSuccessfulSelectionAddsOnlyNewPhotos() {
        val first = mergeSelectedPhotoUris(emptyList(), listOf("content://walk/photo"))
        assertEquals(listOf("content://walk/photo"), first)
        val cancelled = mergeSelectedPhotoUris(first, emptyList())
        assertEquals(first, cancelled)
        val next = mergeSelectedPhotoUris(cancelled, listOf("content://walk/photo", "content://walk/second"))
        assertEquals(listOf("content://walk/photo", "content://walk/second"), next)
    }
}
