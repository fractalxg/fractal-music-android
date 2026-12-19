package io.github.fractalxg.music

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.GZIPInputStream
import kotlin.coroutines.cancellation.CancellationException

// Finish reading the provider before taking the database write lock.
fun Context.importDocument(uri:Uri, db:MusicDb, status:(String)->Unit):String {
    var stage="abrir o documento"
    var temp:File?=null
    return try {
        status("Copiando o arquivo…")
        val local=File.createTempFile("history-", ".tmp", cacheDir)
        temp=local
        val source=try {
            contentResolver.openInputStream(uri)
        } catch(missing:java.io.FileNotFoundException) {
            contentResolver.openFileDescriptor(uri,"r")?.let { android.os.ParcelFileDescriptor.AutoCloseInputStream(it) }
        } ?: throw java.io.FileNotFoundException()
        stage="copiar o arquivo"
        source.use { input ->
            local.outputStream().use { out -> input.copyTo(out,65536) }
        }
        if(local.length()==0L) return "Arquivo vazio. Baixe o JSON completo e tente novamente."
        stage="ler o JSON"
        status("Lendo o histórico…")
        val count=local.inputStream().buffered().use { raw ->
            raw.mark(4)
            val a=raw.read()
            val b=raw.read()
            raw.reset()
            if(a==80 && b==75) return "Extraia o ZIP e selecione o arquivo JSON."
            val stream:InputStream=if(a==31 && b==139) GZIPInputStream(raw) else raw
            val charset=if((a==255 && b==254)||(a==254 && b==255)) Charsets.UTF_16 else Charsets.UTF_8
            stream.bufferedReader(charset).use { reader ->
                db.load(reader){ total ->
                    status("Processando $total reproduções…")
                }
            }
        }
        if(count==0) "Este histórico já está na biblioteca."
        else "$count novas reproduções"
    } catch(e:CancellationException) {
        throw e
    } catch(e:Exception) {
        val detail=e.javaClass.simpleName
        when(e){
            is SecurityException, is java.io.FileNotFoundException ->
                "Sem acesso ao documento ($detail). Salve uma cópia em Downloads e selecione o arquivo novamente."
            is android.database.sqlite.SQLiteFullException -> "Libere espaço no celular para salvar o histórico."
            is android.database.SQLException -> "Falha ao salvar no banco local ($detail). Seus dados foram mantidos."
            is InvalidHistory -> e.message.orEmpty()
            is IOException -> "Falha ao $stage ($detail). Confira o espaço e se o download terminou."
            else -> "Falha ao $stage ($detail). Selecione a exportação original do Last.fm."
        }
    } finally {
        temp?.delete()
    }
}

class InvalidHistory(message:String):Exception(message)
