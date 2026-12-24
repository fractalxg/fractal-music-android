package io.github.fractalxg.music

import java.text.Normalizer

enum class Kind(val label:String){ ARTIST("Artista"), SONG("Música"), ALBUM("Álbum") }
data class Ref(val kind:Kind,val artist:String,val name:String)
fun Play.ref(kind:Kind)=Ref(kind,artist,when(kind){
    Kind.ARTIST -> artist
    Kind.SONG -> title
    Kind.ALBUM -> album
})
private val accents=Regex("\\p{M}+")
private fun String.foldText()=Normalizer.normalize(lowercase(),Normalizer.Form.NFD).replace(accents,"")
private val allowedArt=Regex("""https://lastfm-img\.freetls\.fastly\.net/i/u/[a-zA-Z0-9]+/[a-fA-F0-9]{32}\.(jpg|png|webp|jpeg)""")
fun validCover(url:String)=allowedArt.matches(url) && !url.contains("2a96cbd8b46e442fc41c2b86b821562f")

data class Entry(val ref:Ref,val count:Int){
    val terms=(if(ref.kind==Kind.ARTIST) ref.name else ref.name+" "+ref.artist).foldText()
}

class Catalog(val history:List<Play>,covers:Map<String,*> = emptyMap<String,String>()){
    private val art=mutableMapOf<Ref,String>()
    private val byArtist=history.groupBy { it.artist }
    val entries by lazy { Kind.entries.flatMap { rank(history,it) } }
    init {
        for(p in history) if(validCover(p.cover)){
            art.putIfAbsent(p.ref(Kind.SONG),p.cover)
            if(p.album.isNotBlank()) art.putIfAbsent(p.ref(Kind.ALBUM),p.cover)
        }
        if(covers.isNotEmpty()) for(p in history){
            val ref=p.coverRef()
            val id=covers[ref.coverKey()] as? String ?: continue
            val url=when {
                id.matches(mbid) -> archiveCover(id)
                artSource(id)!=null -> id
                else -> continue
            }
            art.putIfAbsent(ref,url)
            art.putIfAbsent(p.ref(Kind.SONG),url)
        }
    }
    fun cover(ref:Ref)=art[ref]
    fun cover(p:Play)=cover(p.coverRef())
    fun artistId(name:String)=byArtist[name].orEmpty().map { it.artistId }.filter { it.isNotBlank() }.distinct().singleOrNull()
    fun plays(ref:Ref)=byArtist[ref.artist].orEmpty().filter { it.ref(ref.kind)==ref }.sortedByDescending { it.time }
    fun search(text:String,kind:Kind?):List<Entry>{
        val words=text.trim().foldText().split(Regex("\\s+"))
        return entries.filter { e -> (kind==null || e.ref.kind==kind) && words.all { it in e.terms } }
            .sortedWith(compareByDescending<Entry>{it.terms.startsWith(words.first())}.thenByDescending{it.count})
    }
}

fun rank(rows:List<Play>,kind:Kind)=rows.asSequence().filter { kind!=Kind.ALBUM || it.album.isNotBlank() }
    .groupingBy { it.ref(kind) }.eachCount().map { Entry(it.key,it.value) }.sortedByDescending { it.count }
