package io.github.fractalxg.music

import android.net.Uri
import com.google.gson.JsonParser
import java.net.URL
import javax.net.ssl.HttpsURLConnection

private fun fetchJson(url:String):com.google.gson.JsonObject {
    val connection=URL(url).openConnection() as HttpsURLConnection
    try {
        connection.setRequestProperty("User-Agent","FractalMusic/${BuildConfig.VERSION_NAME} (https://github.com/fractalxg/fractal-music-android)")
        connection.connectTimeout=10000
        connection.readTimeout=12000
        return connection.inputStream.bufferedReader().use { JsonParser.parseReader(it).asJsonObject }
    } finally { connection.disconnect() }
}

fun photoFile(id:String):String? {
    require(id.matches(Regex("[a-fA-F0-9]{8}(-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}")))
    val artist=fetchJson("https://musicbrainz.org/ws/2/artist/$id?inc=url-rels&fmt=json")
    val entity=artist["relations"].asJsonArray.firstOrNull { it.asJsonObject["type"].asString=="wikidata" }
        ?.asJsonObject?.get("url")?.asJsonObject?.get("resource")?.asString?.substringAfterLast('/') ?: return null
    require(entity.matches(Regex("Q[0-9]+")))
    val data=fetchJson("https://www.wikidata.org/wiki/Special:EntityData/$entity.json")
    val images=data["entities"].asJsonObject[entity].asJsonObject["claims"].asJsonObject["P18"] ?: return null
    return images.asJsonArray.firstNotNullOfOrNull {
        it.asJsonObject["mainsnak"].asJsonObject["datavalue"]?.asJsonObject?.get("value")?.asString
    }
}

fun photoUrl(file:String)="https://commons.wikimedia.org/wiki/Special:FilePath/"+Uri.encode(file)+"?width=500"
