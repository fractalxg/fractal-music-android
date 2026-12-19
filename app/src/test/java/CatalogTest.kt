package io.github.fractalxg.music

import org.junit.Assert.*
import org.junit.Test

class CatalogTest {
    private val url="https://lastfm-img.freetls.fastly.net/i/u/300x300/"+"a".repeat(32)+".jpg"
    private val p=Play(10,"Banda Á","Coração","Disco",cover=url,artistId="one")
    private val other=p.copy(time=11,artist="Outro",cover="")
    private val recent=p.copy(time=12,cover="",artistId="")
    private val catalog=Catalog(listOf(p,other,recent))
    @Test fun mosaicUsesOnlySelectedPlaysAndCombinesMatchingCovers(){
        val single=p.copy(album="",title="Single",cover=url.replace("a".repeat(32),"b".repeat(32)))
        val all=Catalog(listOf(p,recent,single,other))
        val tiles=mosaic(listOf(recent,single,p,other),all)
        assertEquals(listOf(2,1),tiles.map { it.plays })
        assertEquals(Kind.ALBUM,tiles.first().ref.kind)
        assertEquals(Kind.SONG,tiles.last().ref.kind)
        assertEquals(listOf(single.cover),mosaic(listOf(single),all).map { it.url })
        assertTrue(mosaic(listOf(other),all).isEmpty())
    }

    @Test fun tiedAlbumsKeepOrderAcrossPeriodChanges(){
        val second=p.copy(album="Outro",cover=url.replace("a".repeat(32),"b".repeat(32)))
        val both=listOf(p,second)
        val all=Catalog(both)
        val expected=mosaic(both,all)
        assertEquals(2,expected.size)
        assertEquals(second.cover,mosaic(listOf(second),all).single().url)
        assertEquals(expected,mosaic(both.reversed(),all))
        assertNull(all.cover(recent.copy(album="Terceiro")))
    }
    @Test fun findAcrossCredits(){
        assertEquals(2,catalog.search("coracao",null).size)
        assertEquals(2,catalog.search("  BANDA coração ",Kind.SONG).single().count)
        assertEquals(2,catalog.search("Disco",Kind.ALBUM).size)
        assertEquals("one",catalog.artistId(p.artist))
        assertNull(Catalog(listOf(p,p.copy(artistId="two"))).artistId(p.artist))
    }
    @Test fun detailsAreChronologicalAndIsolated(){
        Kind.entries.forEach { assertEquals(listOf(recent,p),catalog.plays(p.ref(it))) }
        assertEquals(url,catalog.cover(recent))
        assertNull(catalog.cover(other))
        assertTrue(rank(listOf(p.copy(album="")),Kind.ALBUM).isEmpty())
    }
    @Test fun ignoreUnsafeAndGenericArtwork(){
        assertFalse(validCover(url.replace("a".repeat(32),"2a96cbd8b46e442fc41c2b86b821562f")))
        assertFalse(validCover("file:///data/private"))
        assertFalse(validCover(url.replace("fastly.net","example.org")))
        assertFalse(isPrivatePhoto("private-../../test.img"))
    }
}
