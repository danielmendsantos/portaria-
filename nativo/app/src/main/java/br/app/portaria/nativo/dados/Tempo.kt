package br.app.portaria.nativo.dados

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import br.app.portaria.nativo.pixel.Clima
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Locale

/** Um alerta oficial (texto exatamente como veio da fonte). */
data class Alerta(
    val fonte: String,        // "INMET" ou "Defesa Civil (SMS 40199)"
    val titulo: String,
    val texto: String,
    val severidade: String = "",
    val cor: Long = 0xFFF0A030,
    val inicio: String = "",
    val fim: String = "",
    val recebido: Long = 0L,
    val link: String = "",
)

/**
 * O tempo de verdade no lugar onde o celular está:
 * - condição atual (chovendo agora, sol, nublado, frio, tempestade) pela Open-Meteo, com a localização do celular;
 * - alertas oficiais do INMET que valem para o município (pelo código do IBGE);
 * - mensagens da Defesa Civil recebidas por SMS no 40199 (se o controlador deixar o app ler as mensagens).
 * Nada é inventado: sem internet ou sem localização, não muda nada.
 */
object Tempo {
    var cidade by mutableStateOf("")
    var condicao by mutableStateOf("")
    var temperatura by mutableStateOf<Float?>(null)
    var alertas by mutableStateOf<List<Alerta>>(emptyList())
    var atualizado by mutableStateOf(0L)
    var erro by mutableStateOf("")
    @Volatile var pedido = false   // o controlador pediu para atualizar agora

    private var geocode: String? = null
    private var geocodeDe = ""

    fun temLocal(ctx: Context) =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun temSms(ctx: Context) = ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    private fun local(ctx: Context): Location? {
        if (!temLocal(ctx)) return null
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        return listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER)
            .mapNotNull { p -> try { lm.getLastKnownLocation(p) } catch (e: Exception) { null } }
            .maxByOrNull { it.time }
    }

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 12000; c.readTimeout = 15000
        c.setRequestProperty("Accept", "application/json")
        c.setRequestProperty("User-Agent", "PortariaNativo/1.0 (Android)")
        try {
            if (c.responseCode !in 200..299) throw IllegalStateException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally { c.disconnect() }
    }

    private fun sem(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase().trim()

    /** Atualiza tudo. Roda fora da tela principal (chamar numa coroutine de IO). */
    fun atualiza(ctx: Context) {
        val loc = local(ctx)
        if (loc == null) {
            erro = if (temLocal(ctx)) "Sem localização ainda (ligue o GPS/localização)" else "Sem permissão de localização"
        } else {
            try { condicaoAgora(loc.latitude, loc.longitude) ; erro = "" } catch (e: Exception) { erro = "Sem internet para ver o tempo" }
            try { municipio(ctx, loc) } catch (e: Exception) {}
        }
        val lista = ArrayList<Alerta>()
        try { geocode?.let { lista.addAll(inmet(it)) } } catch (e: Exception) {}
        try { if (temSms(ctx)) lista.addAll(sms(ctx)) } catch (e: Exception) {}
        alertas = lista
        // alerta oficial de tempestade valendo agora também liga os raios
        val alertaRaios = lista.any { a -> sem(a.titulo + " " + a.texto).let { "tempestade" in it || "raio" in it || "descargas eletricas" in it } }
        Clima.tempestade = Clima.tempestade || alertaRaios
        atualizado = System.currentTimeMillis()
    }

    /** Condição de agora (não é previsão): chuva nos últimos 15 minutos, nuvens, temperatura e código do tempo. */
    private fun condicaoAgora(lat: Double, lon: Double) {
        val u = "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f".format(Locale.US, lat, lon) +
            "&current=temperature_2m,precipitation,rain,showers,weather_code,cloud_cover,is_day&timezone=auto"
        val c = JSONObject(get(u)).getJSONObject("current")
        val mm = c.optDouble("precipitation", 0.0).toFloat()
        val cod = c.optInt("weather_code", 0)
        val chovendoCod = cod in 51..67 || cod in 80..82 || cod in 95..99
        val chuva = when {
            mm >= 4f || cod in listOf(65, 67, 82, 99) -> 1f
            mm >= 1f || cod in listOf(63, 81, 96, 95) -> .6f
            mm > 0f || chovendoCod -> .3f
            else -> 0f
        }
        Clima.chuva = chuva
        Clima.nuvens = (c.optDouble("cloud_cover", 0.0) / 100.0).toFloat()
        Clima.temperatura = c.optDouble("temperature_2m", Double.NaN).takeIf { !it.isNaN() }?.toFloat()
        Clima.tempestade = cod in 95..99
        temperatura = Clima.temperatura
        condicao = when {
            cod in 95..99 -> "Tempestade com raios"
            chuva >= 1f -> "Chuva forte"
            chuva >= .6f -> "Chovendo"
            chuva > 0f -> "Garoa"
            Clima.nuvens > .7f -> "Nublado"
            Clima.frio -> "Frio"
            c.optInt("is_day", 1) == 1 -> "Sol"
            else -> "Céu limpo"
        }
    }

    /** Descobre o município (e o código do IBGE, que o INMET usa nos alertas). */
    @Suppress("DEPRECATION")
    private fun municipio(ctx: Context, loc: Location) {
        val chave = "%.2f,%.2f".format(Locale.US, loc.latitude, loc.longitude)
        if (geocode != null && chave == geocodeDe) return
        val end = Geocoder(ctx, Locale("pt", "BR")).getFromLocation(loc.latitude, loc.longitude, 1)?.firstOrNull() ?: return
        val nome = end.subAdminArea ?: end.locality ?: return
        val estado = sem((end.adminArea ?: "").removePrefix("State of ").removePrefix("Estado de "))
        cidade = nome
        val ufs = JSONArray(get("https://servicodados.ibge.gov.br/api/v1/localidades/estados"))
        val uf = (0 until ufs.length()).map { ufs.getJSONObject(it) }
            .firstOrNull { sem(it.optString("nome")) == estado || it.optString("sigla").equals(end.adminArea, true) } ?: return
        val ms = JSONArray(get("https://servicodados.ibge.gov.br/api/v1/localidades/estados/${uf.optInt("id")}/municipios"))
        val m = (0 until ms.length()).map { ms.getJSONObject(it) }.firstOrNull { sem(it.optString("nome")) == sem(nome) } ?: return
        geocode = m.opt("id").toString(); geocodeDe = chave
        cidade = m.optString("nome") + " - " + uf.optString("sigla")
    }

    private fun limpa(v: Any?): String = when (v) {
        is JSONArray -> (0 until v.length()).joinToString(" ") { v.optString(it) }
        null, JSONObject.NULL -> ""
        else -> v.toString()
    }.replace(Regex("\\s+"), " ").trim()

    /** Avisos do INMET que valem agora (ou que já vão começar) para o município. */
    private fun inmet(geo: String): List<Alerta> {
        val j = JSONObject(get("https://apiprevmet3.inmet.gov.br/avisos/ativos"))
        val todos = (j.optJSONArray("hoje") ?: JSONArray()).let { a -> (0 until a.length()).map { a.getJSONObject(it) } } +
            (j.optJSONArray("futuro") ?: JSONArray()).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
        val agora = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(System.currentTimeMillis())
        val vistos = HashSet<Any>()
        return todos.filter { a ->
            !a.optBoolean("encerrado") && limpa(a.opt("geocodes")).split(',').map { it.trim() }.contains(geo) && vistos.add(a.opt("id_aviso") ?: a)
        }.mapNotNull { a ->
            val ini = a.optString("inicio").ifEmpty { a.optString("data_inicio").take(10) + " " + a.optString("hora_inicio").take(5) }.take(16)
            val fim = a.optString("fim").ifEmpty { a.optString("data_fim").take(10) + " " + a.optString("hora_fim").take(5) }.take(16)
            if (fim.isNotBlank() && fim < agora) return@mapNotNull null
            val cor = a.optString("aviso_cor").takeIf { Regex("^#[0-9a-fA-F]{6}$").matches(it) }?.let { 0xFF000000 or it.substring(1).toLong(16) } ?: 0xFFF0A030
            Alerta("INMET", limpa(a.opt("descricao")), listOf(limpa(a.opt("riscos")), limpa(a.opt("instrucoes"))).filter { it.isNotEmpty() }.joinToString("\n\n"),
                limpa(a.opt("severidade")), cor, ini, fim, link = "https://alertas2.inmet.gov.br/" + a.opt("id_aviso"))
        }
    }

    /** Mensagens da Defesa Civil (40199) recebidas nas últimas 24 horas. */
    private fun sms(ctx: Context): List<Alerta> {
        val desde = System.currentTimeMillis() - 24 * 3600_000L
        val out = ArrayList<Alerta>()
        ctx.contentResolver.query(Uri.parse("content://sms/inbox"), arrayOf("address", "body", "date"),
            "date > ?", arrayOf(desde.toString()), "date DESC")?.use { c ->
            while (c.moveToNext()) {
                val de = c.getString(0) ?: continue
                if (!de.filter { it.isDigit() }.endsWith("40199")) continue
                val corpo = c.getString(1) ?: continue
                out.add(Alerta("Defesa Civil (SMS 40199)", "Mensagem da Defesa Civil", corpo, recebido = c.getLong(2), cor = 0xFFD04030))
            }
        }
        return out
    }
}
