package io.github.fractalxg.music

import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import org.json.JSONObject

private const val repo="fractalxg/fractal-music-android"
data class Release(val name:String,val size:Long,val url:String)
private fun stream(url:String)=(URL(url).openConnection() as HttpsURLConnection).apply {
    connectTimeout=15000
    readTimeout=30000
    setRequestProperty("User-Agent","FractalMusic")
}.inputStream

fun newer(a:String,b:String):Boolean {
    val x=a.split('.').map(String::toInt)
    val y=b.split('.').map(String::toInt)
    return (0..2).firstOrNull { x[it]!=y[it] }?.let { x[it]>y[it] } ?: false
}

fun latest():Release? {
    val json=stream("https://api.github.com/repos/$repo/releases/latest").bufferedReader().use { JSONObject(it.readText()) }
    val tag=json.getString("tag_name")
    require(tag.matches(Regex("""v\d+\.\d+\.\d+""")))
    val version=tag.drop(1)
    if(!newer(version,BuildConfig.VERSION_NAME)) return null
    val files=json.getJSONArray("assets")
    val name="fractal-music-$version.apk"
    for(i in 0 until files.length()){
        val f=files.getJSONObject(i)
        if(f.getString("name")==name && f.getString("state")=="uploaded")
            return Release(version,f.getLong("size"),"https://github.com/$repo/releases/download/$tag/$name")
    }
    return null
}

fun Context.apk()=File(cacheDir,"updates/update.apk")
@Suppress("DEPRECATION")
fun Context.validate(){
    val flags=if(android.os.Build.VERSION.SDK_INT>=28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
    val next=requireNotNull(packageManager.getPackageArchiveInfo(apk().path,flags))
    val installed=packageManager.getPackageInfo(packageName,flags)
    require(next.packageName==packageName && next.versionCode>installed.versionCode)
    fun signers(info:android.content.pm.PackageInfo) = if(android.os.Build.VERSION.SDK_INT>=28) info.signingInfo?.apkContentsSigners else info.signatures
    val expected=signers(installed)
    require(!expected.isNullOrEmpty() && expected.contentEquals(signers(next)))
}

fun Context.download(r:Release,progress:(Int)->Unit) {
    val file=apk()
    file.parentFile!!.mkdirs()
    try {
        require(r.size in 1..300000000L)
        stream(r.url).use { input ->
            file.outputStream().use { out ->
                val buffer=ByteArray(65536)
                var total=0L
                while(true){
                    val n=input.read(buffer)
                    if(n<0) break
                    total+=n
                    require(total<=r.size)
                    out.write(buffer,0,n)
                    progress((100*total/r.size).toInt())
                }
                require(total==r.size)
            }
        }
        validate()
    } catch(e:Exception){ file.delete(); throw e }
}
fun Context.install(){
    val uri=FileProvider.getUriForFile(this,"$packageName.updates",apk())
    startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
}
