package en.ludo

import android.app.Activity
import android.os.Bundle
import en.ludo.ui.GameView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(GameView(this))
    }
}
