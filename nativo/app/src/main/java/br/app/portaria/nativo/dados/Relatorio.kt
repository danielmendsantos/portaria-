package br.app.portaria.nativo.dados

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import java.io.File
import java.util.Calendar

/**
 * Relatório de entradas e saídas em PDF, igual ao do app antigo (WebView/jsPDF):
 * logo, "Controle de acesso", período, data em que foi gerado, aviso do RH e a tabela
 * #, Nome, Tipo, Veículo, Entrada, Saída. No mês, as linhas são separadas por dia.
 */
object Relatorio {
    val MESES = listOf("janeiro", "fevereiro", "março", "abril", "maio", "junho", "julho", "agosto", "setembro", "outubro", "novembro", "dezembro")
    private val DIAS = listOf("domingo", "segunda-feira", "terça-feira", "quarta-feira", "quinta-feira", "sexta-feira", "sábado")

    private fun cal(t: Long) = Calendar.getInstance().apply { timeInMillis = t }
    private fun p2(n: Int) = n.toString().padStart(2, '0')
    fun fT(t: Long) = cal(t).let { p2(it.get(Calendar.HOUR_OF_DAY)) + ":" + p2(it.get(Calendar.MINUTE)) + ":" + p2(it.get(Calendar.SECOND)) }
    fun fHM(t: Long) = cal(t).let { p2(it.get(Calendar.HOUR_OF_DAY)) + ":" + p2(it.get(Calendar.MINUTE)) }
    fun fD(t: Long) = cal(t).let { p2(it.get(Calendar.DAY_OF_MONTH)) + "/" + p2(it.get(Calendar.MONTH) + 1) + "/" + it.get(Calendar.YEAR) }
    fun longDay(t: Long) = cal(t).let { c -> DIAS[c.get(Calendar.DAY_OF_WEEK) - 1].replaceFirstChar { it.uppercase() } + ", " + c.get(Calendar.DAY_OF_MONTH) + " de " + MESES[c.get(Calendar.MONTH)] }
    private fun plural(n: Int, a: String, b: String) = "$n " + if (n == 1) a else b

    fun inicioDoMes(t: Long) = cal(inicioDoDia(t)).apply { set(Calendar.DAY_OF_MONTH, 1) }.timeInMillis
    fun fimDoMes(t: Long) = cal(inicioDoMes(t)).apply { add(Calendar.MONTH, 1) }.timeInMillis
    fun fimDoDia(t: Long) = cal(inicioDoDia(t)).apply { add(Calendar.DAY_OF_MONTH, 1) }.timeInMillis

    fun rotulo(a: Long, mes: Boolean): String {
        val c = cal(a)
        return if (mes) "Entradas e saídas do mês de " + MESES[c.get(Calendar.MONTH)] + " de " + c.get(Calendar.YEAR)
        else "Entradas e saídas do dia " + c.get(Calendar.DAY_OF_MONTH) + " de " + MESES[c.get(Calendar.MONTH)] + " de " + c.get(Calendar.YEAR)
    }

    fun arquivo(a: Long, mes: Boolean): String {
        val c = cal(a)
        return if (mes) "Folha do mês - " + MESES[c.get(Calendar.MONTH)] + " de " + c.get(Calendar.YEAR) + ".pdf"
        else "Folha do dia - " + fD(a).replace('/', '-') + ".pdf"
    }

    /** Uma linha da tabela. */
    class Linha(val dia: Long, val nome: String, val tipo: String, val veiculo: String, val entrada: String, val saida: String)

    private fun palavras(s: String) = s.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        .joinToString(" ") { w -> if (w.any { it.isDigit() || it == '-' } || w.length <= 2) w.uppercase() else w.lowercase().replaceFirstChar { it.uppercase() } }

    /** As visitas do período [a, b), da mais antiga para a mais nova. */
    fun linhas(repo: Repo, a: Long, b: Long): List<Linha> {
        val vs = repo.visitas.filter { it.entrada in a until b }.sortedBy { it.entrada }
        fun nomeDe(id: String) = repo.pessoa(id)?.nome ?: repo.visitas.lastOrNull { it.pid == id }?.nome ?: ""
        return vs.map { v ->
            val p = repo.pessoa(v.pid)
            val tipo = when (p?.tipo) { "visitante" -> "Visitante"; null -> ""; else -> "Funcionário" }
            val veic = if (!v.deCarro) "" else {
                val c = p?.carro
                when {
                    c != null && c.modelo.isNotBlank() -> palavras(c.modelo)
                    c?.moto == true -> "Moto"
                    else -> "Carro"
                }
            }
            val com = if (v.motorista.isNotEmpty()) nomeDe(v.motorista) else ""
            val saiuCom = if (v.saiuCom.isNotEmpty()) nomeDe(v.saiuCom) else ""
            Linha(inicioDoDia(v.entrada), v.nome, tipo, veic,
                fHM(v.entrada) + if (com.isNotEmpty()) "\ncom $com" else "",
                v.saida?.let { fHM(it) + if (saiuCom.isNotEmpty()) "\ncom $saiuCom" else "" } ?: "")
        }
    }

    // ---------- desenho do PDF (A4 em pontos, como o jsPDF) ----------
    const val PW = 595
    const val PH = 842
    private const val M = 40f
    private val COLS = floatArrayOf(24f, 0f, 66f, 96f, 82f, 82f).also { it[1] = PW - 2 * M - (24f + 66f + 96f + 82f + 82f) }
    private val HEAD = listOf("#", "Nome", "Tipo", "Veículo", "Entrada", "Saída")

    private fun tinta(tam: Float, negrito: Boolean = false, cor: Int = 0xFF000000.toInt()) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = tam; color = cor; typeface = Typeface.create(Typeface.SANS_SERIF, if (negrito) Typeface.BOLD else Typeface.NORMAL)
    }

    /** Quebra o texto para caber em [w] (respeita as quebras de linha que já existem). */
    private fun quebra(s: String, p: Paint, w: Float): List<String> {
        val out = ArrayList<String>()
        for (par in s.split('\n')) {
            var linha = ""
            for (pal in par.split(' ')) {
                val tenta = if (linha.isEmpty()) pal else "$linha $pal"
                if (p.measureText(tenta) <= w || linha.isEmpty()) linha = tenta else { out.add(linha); linha = pal }
            }
            out.add(linha)
        }
        return out
    }

    /** Gera o PDF do período e salva em [destino]. */
    fun gera(ctx: Context, repo: Repo, a: Long, b: Long, mes: Boolean, destino: File, agora: Long = System.currentTimeMillis()): File {
        val doc = PdfDocument()
        var pagina: PdfDocument.Page? = null
        desenha(ctx, repo, a, b, mes, agora, { n ->
            pagina?.let { doc.finishPage(it) }
            doc.startPage(PdfDocument.PageInfo.Builder(PW, PH, n).create()).also { pagina = it }.canvas
        })
        pagina?.let { doc.finishPage(it) }
        destino.parentFile?.mkdirs()
        destino.outputStream().use { doc.writeTo(it) }
        doc.close()
        return destino
    }

    /** Desenha as páginas (A4 em pontos); [pagina] devolve o Canvas da página n (1, 2, ...). */
    fun desenha(ctx: Context, repo: Repo, a: Long, b: Long, mes: Boolean, agora: Long, pagina: (Int) -> Canvas) {
        val rot = rotulo(a, mes)
        val ls = linhas(repo, a, b)
        val logo = try { ctx.assets.open("relatorio/logo.png").use { BitmapFactory.decodeStream(it) } } catch (e: Exception) { null }
        val linhaPreta = Paint().apply { color = 0xFF000000.toInt(); strokeWidth = .8f }
        val linhaCinza = Paint().apply { color = 0xFF969696.toInt(); strokeWidth = .25f }
        val corpo = tinta(9.5f)
        val corpoMenor = tinta(9f)
        val cab = tinta(9.5f, true)
        var n = 0
        lateinit var cv: Canvas
        var y = 0f

        fun rodape() {
            val f = tinta(8f)
            cv.drawText("Controle de acesso · $rot", M, PH - 22f, f)
            val t = "Página $n"
            cv.drawText(t, PW - M - f.measureText(t), PH - 22f, f)
        }
        fun cabecalhoTabela() {
            var x = M
            val base = y + 6f + 9.5f * .86f
            for ((i, h) in HEAD.withIndex()) { cv.drawText(h, x + 4f, base, cab); x += COLS[i] }
            y += 6f + 9.5f * 1.15f + 6f
            cv.drawLine(M, y, PW - M, y, linhaPreta)
        }
        fun novaPagina(primeira: Boolean) {
            n++
            cv = pagina(n)
            if (primeira) {
                if (logo != null) cv.drawBitmap(logo, Rect(0, 0, logo.width, logo.height), RectF(M, 30f, M + 57f, 90f), Paint(Paint.FILTER_BITMAP_FLAG))
                val tx = if (logo != null) M + 74f else M
                cv.drawText("Controle de acesso", tx, 50f, tinta(18f, true))
                cv.drawText(rot, tx, 66f, tinta(10.5f))
                cv.drawText("Gerado em " + fD(agora) + " às " + fHM(agora), tx, 82f, tinta(9.5f))
                cv.drawLine(M, 104f, PW - M, 104f, linhaPreta)
                cv.drawText("Ao final de todo expediente, envie esta folha para o contato “RH NAS” no WhatsApp do celular da empresa.", M, 122f, tinta(9.5f, true))
                y = 134f
            } else y = 40f
            rodape()
            if (ls.isNotEmpty()) cabecalhoTabela()
        }

        novaPagina(true)
        if (ls.isEmpty()) {
            cv.drawText("Nenhuma entrada ou saída registrada neste período.", M, y + 8f, tinta(10f))
        } else {
            var dia = -1L
            var k = 0
            for (l in ls) {
                if (mes && l.dia != dia) {
                    dia = l.dia; k = 0
                    val c = ls.count { it.dia == dia }
                    val h = 7f + 9.5f * 1.15f + 7f
                    if (y + h > PH - 44f) novaPagina(false)
                    cv.drawRect(M, y, PW - M, y + h, Paint().apply { color = 0xFFE8E8E8.toInt() })
                    cv.drawText(longDay(dia) + " de " + cal(dia).get(Calendar.YEAR) + "  ·  " + plural(c, "registro", "registros"), M + 6f, y + 7f + 9.5f * .86f, cab)
                    y += h
                }
                k++
                val cels = listOf("$k", l.nome, l.tipo, l.veiculo, l.entrada, l.saida)
                val txt = cels.mapIndexed { i, s ->
                    val p = if ((i == 4 || i == 5) && '\n' in s) corpoMenor else corpo
                    p to quebra(s, p, COLS[i] - 8f)
                }
                val alt = 6f + txt.maxOf { (p, ls2) -> ls2.size * p.textSize * 1.15f } + 6f
                if (y + alt > PH - 44f) novaPagina(false)
                var x = M
                for ((i, par) in txt.withIndex()) {
                    val (p, ls2) = par
                    var by = y + 6f + p.textSize * .86f
                    for (s in ls2) { cv.drawText(s, x + 4f, by, p); by += p.textSize * 1.15f }
                    x += COLS[i]
                }
                y += alt
                cv.drawLine(M, y, PW - M, y, linhaCinza)
            }
        }
    }

    // ---------- enviar e abrir ----------
    fun pasta(ctx: Context) = File(ctx.cacheDir, "pdf")

    private fun uri(ctx: Context, f: File) = FileProvider.getUriForFile(ctx, ctx.packageName + ".arquivos", f)

    /** Envia no WhatsApp (se não tiver WhatsApp, abre a lista de apps para compartilhar). */
    fun whatsapp(ctx: Context, f: File) {
        val u = uri(ctx, f)
        fun intent(pacote: String?) = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"; putExtra(Intent.EXTRA_STREAM, u); clipData = ClipData.newRawUri(f.name, u)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); if (pacote != null) setPackage(pacote)
        }
        for (pk in listOf("com.whatsapp", "com.whatsapp.w4b")) {
            try { ctx.startActivity(intent(pk).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (e: ActivityNotFoundException) {}
        }
        compartilha(ctx, f)
    }

    fun compartilha(ctx: Context, f: File) {
        val u = uri(ctx, f)
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"; putExtra(Intent.EXTRA_STREAM, u); clipData = ClipData.newRawUri(f.name, u)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(i, "Enviar PDF").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Abre o PDF num leitor de PDF do celular. */
    fun abre(ctx: Context, f: File): Boolean {
        val i = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri(ctx, f), "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try { ctx.startActivity(i); true } catch (e: ActivityNotFoundException) { false }
    }
}
