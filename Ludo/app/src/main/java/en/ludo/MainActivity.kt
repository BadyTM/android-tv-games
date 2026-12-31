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
import en.ludo.ui.SoundPlayer

class MainActivity : Activity() {
    private lateinit var storage: GameStorage
    private lateinit var session: GameSession
    private lateinit var sounds: SoundPlayer
    private lateinit var gameView: GameView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        storage = GameStorage(this)
        session = GameSession(
            rules = GameRules(RandomDice()),
            savedGame = storage.loadGame(),
            isSoundOn = storage.loadSoundOn(),
            playerCount = storage.loadPlayerCount(),
            colorOrder = storage.loadColors(),
            onQuit = ::finish,
        )
        sounds = SoundPlayer(this)
        gameView = GameView(this, session, sounds)
        setContentView(gameView)
        gameView.requestFocus()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                gameView::back,
            )
        }
    }

    override fun onPause() {
        super.onPause()
        storage.save(session.gameToSave, session.isSoundOn, session.playerCount, session.colorOrder)
    }

    override fun onStop() {
        super.onStop()
        // Coming back from the TV home screen starts in the main menu, like a fresh start.
        gameView.showMainMenu()
    }

    override fun onDestroy() {
        super.onDestroy()
        sounds.release()
    }

    /** Only called before Android 13. Newer versions use the callback registered above. */
    @Suppress("OVERRIDE_DEPRECATION")
    @SuppressLint("GestureBackNavigation", "MissingSuperCall")
    override fun onBackPressed() = gameView.back()
}
