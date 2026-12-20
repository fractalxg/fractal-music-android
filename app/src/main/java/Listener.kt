package io.github.fractalxg.music

import android.content.ComponentName
import android.media.MediaMetadata as Meta
import android.media.session.*
import android.os.*
import android.service.notification.NotificationListenerService
import java.util.concurrent.Executors

class Listener:NotificationListenerService(){
    private val handler=Handler(Looper.getMainLooper())
    private val writer=Executors.newSingleThreadExecutor()
    private val sessions by lazy { getSystemService(MediaSessionManager::class.java) }
    private val tracker=Tracker()
    private val prefs by lazy { getSharedPreferences("players",0) }
    private var connected=false

    override fun onListenerConnected(){
        connected=true
        handler.removeCallbacksAndMessages(null)
        tick()
    }
    override fun onListenerDisconnected(){
        connected=false
        handler.removeCallbacksAndMessages(null)
        idle("Scrobbler desconectado")
    }
    override fun onDestroy(){ onListenerDisconnected(); writer.shutdown(); super.onDestroy() }

    private fun idle(text:String){
        tracker.reset()
        monitor.value=Monitor(notice=text)
    }

    private fun tick(){
        if(!connected) return
        try { poll() } catch(e:Exception){ idle("Não foi possível consultar a sessão de mídia") }
        handler.postDelayed({tick()},if(players.values.none {prefs.getBoolean(it,false)}) 10000L else if(tracker.live==null) 3000L else 1000L)
    }

    private fun poll(){
        if(players.values.none { prefs.getBoolean(it,false) }) return idle("Escolha um player em Ajustes")
        val active=sessions.getActiveSessions(ComponentName(this,Listener::class.java))
            .filter { prefs.getBoolean(it.packageName,false) }
            .mapNotNull { player -> player.playbackState?.let { player to it } }
        val (player,state)=active.firstOrNull { it.second.state==PlaybackState.STATE_PLAYING }
            ?: active.firstOrNull { it.second.state==PlaybackState.STATE_PAUSED || it.second.state==PlaybackState.STATE_BUFFERING }
            ?: return idle("Scrobbler ativo • Aguardando música")
        val meta=player.metadata ?: return idle("Aguardando dados da faixa")
        val artist=meta.getString(Meta.METADATA_KEY_ARTIST).orEmpty()
        val title=meta.getString(Meta.METADATA_KEY_TITLE).orEmpty()
        val album=meta.getString(Meta.METADATA_KEY_ALBUM).orEmpty()
        val duration=meta.getLong(Meta.METADATA_KEY_DURATION)
        val playing=state.state==PlaybackState.STATE_PLAYING
        val now=SystemClock.elapsedRealtime()
        val pos=if(!playing || state.position<0 || state.lastPositionUpdateTime<=0) state.position else
            state.position+((now-state.lastPositionUpdateTime)*state.playbackSpeed).toLong()
        val row=Play(System.currentTimeMillis()/1000,artist,title,album,player.packageName)
        val pending=tracker.sample(row,duration,playing,now,pos)
        monitor.value=Monitor(tracker.live)
        if(pending!=null) writer.execute {
            val id=runCatching { MusicDb.get(this).library().save(listOf(pending.copy(durationMs=duration.coerceIn(0,86400000)))).single() }.getOrNull()
            when(id){
                null -> audit("writeError","Falha ao salvar no banco")
                -1L -> audit("write","Duplicado ignorado")
                else -> audit("write","Salvo")
            }
            if(id!=null && id!=-1L) { scheduleMetadata(); runCatching { refreshWidgets() } }
            handler.post {
                if(connected && tracker.live?.play===pending){
                    tracker.finish(pending,id)
                    monitor.value=Monitor(tracker.live)
                }
            }
        }
    }
}
