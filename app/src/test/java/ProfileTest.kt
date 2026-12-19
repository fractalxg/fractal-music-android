package io.github.fractalxg.music

import com.google.gson.JsonParser
import org.junit.Assert.*
import org.junit.Test

class ProfileTest {
    private val play=Play(1,"A","Faixa","Disco")
    private val catalog=Catalog(listOf(play,play.copy(time=2,title="Outra"),
        play.copy(artist="B"),play.copy(artist="C"),play.copy(artist="D")))
    private val labels=mapOf("A" to "Rock","B" to " rock ","C" to "pop")
    @Test fun relatedArtistsUseSavedGenres(){
        val artist=profile(play.ref(Kind.ARTIST),catalog,labels)
        assertEquals(1,artist.position)
        assertEquals(listOf("B"),artist.peers.map { it.ref.name })
        assertTrue(profile(play.ref(Kind.ARTIST),catalog,emptyMap()).peers.isEmpty())
    }
    @Test fun ranksRespectTiesAndCredits(){
        assertEquals(2,profile(play.copy(artist="D").ref(Kind.ALBUM),catalog,labels).position)
        val song=profile(play.ref(Kind.SONG),catalog,labels)
        assertEquals(2,song.artistTotal)
        assertEquals(1,song.position)
    }
    @Test fun biographyMatchesEntityAndLanguage(){
        val data=JsonParser.parseString("""{"entities":{"Q1":{"sitelinks":{"ptwiki":{"title":"Banda"}}}}}""").asJsonObject
        assertEquals("Banda",wikiTitle(data,"Q1"))
        assertNull(wikiTitle(data,"Q2"))
        fun page(extra:String)=JsonParser.parseString("""{"query":{"pages":[{"extract":" Texto "$extra}]}}""").asJsonObject
        assertEquals("Texto",intro(page("")))
        assertNull(intro(page(""","pageprops":{"disambiguation":""}""")))
        assertNull(intro(page(""","missing":true""")))
    }
}
