package en.ludo

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.window.OnBackInvokedDispatcher
import en.ludo.rules.GameRules
import en.ludo.rules.RandomDice
import en.ludo.ui.GameSession
import en.ludo.ui.GameView

class MainActivity : Activity() {
    private lateinit var gameView: GameView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        gameView = GameView(this, GameSession(GameRules(RandomDice()), onQuit = ::finish))
        setContentView(gameView)
        gameView.requestFocus()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                gameView::back,
            )
        }
    }

    /** Only called before Android 13. Newer versions use the callback registered above. */
    @Suppress("OVERRIDE_DEPRECATION")
    @SuppressLint("GestureBackNavigation", "MissingSuperCall")
    override fun onBackPressed() = gameView.back()
}
