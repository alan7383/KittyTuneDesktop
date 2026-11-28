package com.alananasss.kittytune.data

import com.alananasss.kittytune.domain.Track
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class StoredLikesTest {
    @Test fun cleanLibraryReusesListAndNeedsNoRewrite() {
        val tracks=listOf(
            Track(id=1,title="one",artworkUrl=null,durationMs=1000,user=null,likedAt=5L),
            Track(id=-2,title="two",artworkUrl=null,durationMs=1000,user=null,likedAt=7L,source="vk")
        )
        val result=prepareStoredLikes(tracks,emptySet(),1000L)
        assertSame(tracks,result.tracks);assertFalse(result.changed)
    }
    @Test fun migrationAndBlacklistMatchPreviousBehaviorExactly() {
        val random=Random(93)
        val now = 1000000L
        val maxAllowedTime = now + 86_400_000L
        repeat(100) {
            val tracks=List(200) { index ->
                Track(id=index.toLong()-100,title="track $index",artworkUrl=null,durationMs=1000,user=null,likedAt=when(index%4){0->null;1->0L;else->index.toLong()})
            }
            val blacklist=tracks.filter {random.nextBoolean()}.map{it.id}.toSet()
            val expected=tracks.mapIndexed {index,track ->
                val validLikedAt = track.likedAt?.takeIf { it in 1..maxAllowedTime }
                if(validLikedAt==null) track.copy(likedAt=now-index*1000) else track.copy(likedAt=validLikedAt)
            }.filter{it.id !in blacklist}
            val actual=prepareStoredLikes(tracks,blacklist,now,maxAllowedTime)
            assertEquals(expected,actual.tracks)
            assertEquals(expected!=tracks,actual.changed)
        }
    }
    @Test fun emptyAndAllBlacklistedLibrariesRemainEmpty() {
        assertFalse(prepareStoredLikes(emptyList(),emptySet(),0).changed)
        val result=prepareStoredLikes(listOf(Track(id=1,title="x",artworkUrl=null,durationMs=1000,user=null,likedAt=10L)),setOf(1L),100)
        assertTrue(result.changed); assertTrue(result.tracks.isEmpty())
    }
}
