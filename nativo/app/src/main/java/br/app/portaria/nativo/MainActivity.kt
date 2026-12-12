package br.app.portaria.nativo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.remember
import br.app.portaria.nativo.dados.Repo
import br.app.portaria.nativo.pixel.Arte
import br.app.portaria.nativo.ui.App

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Arte.init(this)
        val repo = Repo.abrir(this)
        setContent { App(remember { repo }) }
    }
}
