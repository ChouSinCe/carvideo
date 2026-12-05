package com.chousince.carvideo

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient

/**
 * Streams a YouTube playlist with YouTube's official embedded (IFrame) player
 * inside a WebView. Quality is left on YouTube's automatic setting, so it adapts
 * to the connection speed. Ads are YouTube's own; they are not touched.
 */
class YouTubeController(context: Context, private val listener: Listener) {

    interface Listener {
        fun onYouTubeStateChanged()
        fun onYouTubeProgress(videoId: String, timeSec: Double)
        fun onYouTubeMessage(message: String?)
    }

    private val main = Handler(Looper.getMainLooper())
    private var consecutiveErrors = 0

    var isPlaying = false
        private set

    @SuppressLint("SetJavaScriptEnabled")
    val webView: WebView = WebView(context).apply {
        setBackgroundColor(Color.BLACK)
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        webViewClient = WebViewClient()
        webChromeClient = WebChromeClient()
        addJavascriptInterface(Bridge(), "Android")
    }

    fun load(playlistId: String, shuffle: Boolean, resumeVideoId: String?, resumeTimeSec: Double) {
        consecutiveErrors = 0
        isPlaying = false
        listener.onYouTubeMessage("Loading YouTube…")
        webView.loadDataWithBaseURL(BASE_URL, html(playlistId, shuffle, resumeVideoId, resumeTimeSec),
            "text/html", "utf-8", null)
    }

    fun stop() {
        isPlaying = false
        webView.loadUrl("about:blank")
    }

    fun destroy() {
        webView.destroy()
    }

    fun play() = js("cv.play()")
    fun pause() = js("cv.pause()")
    fun next() = js("cv.next()")
    fun previous() = js("cv.prev()")
    fun seekBy(seconds: Int) = js("cv.seekBy($seconds)")
    fun setShuffle(on: Boolean) = js("cv.shuffle($on)")

    private fun js(code: String) = webView.evaluateJavascript("try{$code}catch(e){}", null)

    private inner class Bridge {
        @JavascriptInterface
        fun onState(state: Int, videoId: String, timeSec: Double) = main.post {
            val playing = state == 1
            if (playing) {
                consecutiveErrors = 0
                listener.onYouTubeMessage(null)
            }
            if (playing != isPlaying) {
                isPlaying = playing
                listener.onYouTubeStateChanged()
            }
            if (videoId.isNotEmpty()) listener.onYouTubeProgress(videoId, timeSec)
        }

        @JavascriptInterface
        fun onError(code: Int) = main.post {
            // 100: removed, 101/150: owner blocks embedding, 152/153: player config. Skip it.
            consecutiveErrors++
            if (consecutiveErrors <= 5) {
                next()
            } else {
                isPlaying = false
                listener.onYouTubeStateChanged()
                listener.onYouTubeMessage("YouTube won't play these videos here (error $code)")
            }
        }
    }

    private fun html(list: String, shuffle: Boolean, resumeId: String?, resumeTime: Double): String {
        val safeList = list.filter { it.isLetterOrDigit() || it == '_' || it == '-' }
        val safeId = resumeId.orEmpty().filter { it.isLetterOrDigit() || it == '_' || it == '-' }
        return """
<!DOCTYPE html><html><head>
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="referrer" content="strict-origin-when-cross-origin">
<style>html,body{margin:0;height:100%;background:#000;overflow:hidden}#p{width:100%;height:100%}</style>
</head><body><div id="p"></div>
<script>
var LIST='$safeList', SHUFFLE=$shuffle, RESUME_ID='$safeId', RESUME_T=$resumeTime;
var player=null, started=false, resumeSeek=0;
function report(){
  try{ var d=player.getVideoData()||{};
       Android.onState(player.getPlayerState(), d.video_id||'', player.getCurrentTime()||0); }catch(e){}
}
function onYouTubeIframeAPIReady(){
  player=new YT.Player('p',{width:'100%',height:'100%',
    playerVars:{autoplay:1,playsinline:1,rel:0,controls:1,origin:'$ORIGIN'},
    events:{
      onReady:function(){ player.cuePlaylist({listType:'playlist',list:LIST}); },
      onStateChange:onState,
      onError:function(e){ Android.onError(e.data); }
    }});
}
function onState(e){
  if(e.data===YT.PlayerState.CUED && !started){
    started=true;
    player.setLoop(true);
    if(SHUFFLE) player.setShuffle(true);
    var list=player.getPlaylist()||[];
    var i=RESUME_ID?list.indexOf(RESUME_ID):-1;
    if(i>=0){ resumeSeek=RESUME_T; player.playVideoAt(i); } else { player.playVideoAt(0); }
    return;
  }
  if(e.data===YT.PlayerState.PLAYING && resumeSeek>5){ var t=resumeSeek; resumeSeek=0; player.seekTo(t,true); }
  report();
}
setInterval(function(){ if(player&&player.getPlayerState) report(); },5000);
var cv={
  play:function(){player.playVideo();},
  pause:function(){player.pauseVideo();},
  next:function(){player.nextVideo();},
  prev:function(){player.previousVideo();},
  seekBy:function(s){player.seekTo(Math.max(0,player.getCurrentTime()+s),true);},
  shuffle:function(b){player.setShuffle(b);}
};
</script>
<script src="https://www.youtube.com/iframe_api"></script>
</body></html>
""".trimIndent()
    }

    private companion object {
        const val ORIGIN = "https://chousince.github.io"
        const val BASE_URL = "https://chousince.github.io/carvideo/"
    }
}
