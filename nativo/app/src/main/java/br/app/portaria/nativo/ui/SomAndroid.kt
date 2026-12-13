package br.app.portaria.nativo.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import br.app.portaria.nativo.pixel.Som

/** Toca os sons de assets/som/ com o SoundPool do Android. */
class SomAndroid(ctx: Context) : Som.Tocador {
    private val pool = SoundPool.Builder().setMaxStreams(12)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
        .build()
    private val ids = HashMap<String, Int>()
    private val prontos = HashSet<Int>()
    private val tocando = HashMap<String, Int>()      // fundo -> stream
    private val volumes = HashMap<String, Float>()
    private var querFundos: Map<String, Float> = emptyMap()
    private val prefs = ctx.getSharedPreferences("portaria", Context.MODE_PRIVATE)

    init {
        pool.setOnLoadCompleteListener { _, id, ok -> if (ok == 0) { prontos.add(id); fundos(querFundos) } }
        for (f in ctx.assets.list("som") ?: emptyArray()) if (f.endsWith(".ogg")) {
            try { ctx.assets.openFd("som/$f").use { ids[f.removeSuffix(".ogg")] = pool.load(it, 1) } } catch (e: Exception) {}
        }
        Som.mudo = prefs.getBoolean("mudo", false)
    }

    fun salvaMudo() { prefs.edit().putBoolean("mudo", Som.mudo).apply() }

    override fun toca(nome: String, volume: Float) {
        val id = ids[nome] ?: return
        if (id !in prontos) return
        val v = volume.coerceIn(0f, 1f)
        pool.play(id, v, v, 1, 0, 1f)
    }

    override fun fundos(vol: Map<String, Float>) {
        querFundos = vol
        for ((nome, s) in tocando.toList()) if ((vol[nome] ?: 0f) <= 0.01f) { pool.stop(s); tocando.remove(nome); volumes.remove(nome) }
        for ((nome, v0) in vol) {
            val v = v0.coerceIn(0f, 1f)
            if (v <= 0.01f) continue
            val s = tocando[nome]
            if (s == null) {
                val id = ids[nome] ?: continue
                if (id !in prontos) continue
                val n = pool.play(id, v, v, 0, -1, 1f)
                if (n != 0) { tocando[nome] = n; volumes[nome] = v }
            } else if (kotlin.math.abs((volumes[nome] ?: 0f) - v) > .02f) { pool.setVolume(s, v, v); volumes[nome] = v }
        }
    }

    fun pausa() { pool.autoPause() }
    fun volta() { pool.autoResume() }
}
