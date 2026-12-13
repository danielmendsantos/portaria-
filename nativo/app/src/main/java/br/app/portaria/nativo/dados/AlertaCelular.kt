package br.app.portaria.nativo.dados

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer

/**
 * Os alertas de emergência que chegam no próprio celular ("Defesa Civil Alerta", o aviso que apita
 * na tela por causa da antena onde o celular está, sem cadastro nenhum).
 *
 * O Android não deixa um app comum receber esses alertas direto da antena, mas o próprio celular
 * mostra cada um como notificação do app de "Alertas de emergência". Com o "Acesso a notificações"
 * liberado, este serviço lê essa notificação e guarda o texto exatamente como chegou.
 */
class AlertaCelular : NotificationListenerService() {

    override fun onListenerConnected() {
        // o que já estiver na barra de notificações quando o acesso for liberado
        try { activeNotifications?.forEach { guarda(it) } } catch (e: Exception) {}
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) { sbn?.let { guarda(it) } }

    private fun guarda(sbn: StatusBarNotification) {
        if (!ehAlerta(sbn.packageName)) return
        val ex = sbn.notification?.extras ?: return
        val titulo = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val texto = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim().orEmpty()
        if (texto.isEmpty() && titulo.isEmpty()) return
        val hora = sbn.postTime.takeIf { it > 0 } ?: System.currentTimeMillis()
        salva(applicationContext, titulo.ifEmpty { "Alerta de emergência" }, texto, hora)
    }

    companion object {
        private const val CHAVE = "alertas_celular"
        private const val DIA = 24 * 3600_000L

        /** Apps do sistema que mostram os alertas de emergência (cada marca de celular tem o seu). */
        fun ehAlerta(pacote: String?): Boolean {
            val p = pacote?.lowercase() ?: return false
            return "cellbroadcast" in p || "cmas" in p || "emergencyalert" in p || "etws" in p || "publicalert" in p ||
                p == "com.android.emergency" || p == "com.samsung.android.emergency"
        }

        /** Esta versão do app tem o leitor de alertas? (só a versão "com alertas") */
        fun disponivel(ctx: Context) = try { ctx.packageManager.getServiceInfo(componente(ctx), 0); true } catch (e: Exception) { false }

        fun temAcesso(ctx: Context) = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

        fun componente(ctx: Context) = ComponentName(ctx, AlertaCelular::class.java)

        private fun sem(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase()

        @Synchronized
        fun salva(ctx: Context, titulo: String, texto: String, hora: Long) {
            val prefs = ctx.getSharedPreferences("portaria", Context.MODE_PRIVATE)
            val velhos = lidos(ctx)
            if (velhos.any { it.texto == texto && it.titulo == titulo }) return
            val a = JSONArray()
            (listOf(Alerta(FONTE, titulo, texto, recebido = hora, cor = 0xFFD04030)) + velhos)
                .filter { System.currentTimeMillis() - it.recebido < DIA }.take(20)
                .forEach { a.put(JSONObject().put("t", it.titulo).put("x", it.texto).put("h", it.recebido)) }
            prefs.edit().putString(CHAVE, a.toString()).apply()
            // aparece na hora na tela (e liga os raios se for de tempestade)
            Handler(Looper.getMainLooper()).post { Tempo.juntaCelular(lidos(ctx)) }
        }

        const val FONTE = "Alerta no celular (Defesa Civil)"

        /** Alertas recebidos no celular nas últimas 24 horas, o mais novo primeiro. */
        fun lidos(ctx: Context): List<Alerta> {
            val s = ctx.getSharedPreferences("portaria", Context.MODE_PRIVATE).getString(CHAVE, null) ?: return emptyList()
            return try {
                val a = JSONArray(s)
                (0 until a.length()).map { a.getJSONObject(it) }
                    .map { Alerta(FONTE, it.optString("t"), it.optString("x"), recebido = it.optLong("h"), cor = 0xFFD04030) }
                    .filter { System.currentTimeMillis() - it.recebido < DIA }
            } catch (e: Exception) { emptyList() }
        }

        fun ehTempestade(a: Alerta) = sem(a.titulo + " " + a.texto).let { "tempestade" in it || "raio" in it || "descargas eletricas" in it }
    }
}
