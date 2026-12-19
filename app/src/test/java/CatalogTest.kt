package io.github.fractalxg.music

import org.junit.Assert.*
import org.junit.Test

class CatalogTest {
    private val url="https://lastfm-img.freetls.fastly.net/i/u/300x300/"+"a".repeat(32)+".jpg"
    private val p=Play(10,"Banda Á","Coração","Disco",cover=url,artistId="one")
    private val other=p.copy(time=11,artist="Outro",cover="")
    private val recent=p.copy(time=12,cover="",artistId="")
    private val catalog=Catalog(listOf(p,other,recent))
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
