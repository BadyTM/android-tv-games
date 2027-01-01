package en.ludo

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.window.OnBackInvokedDispatcher
import en.ludo.remote.PhoneServer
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

    /** Runs only while the game is on screen and the phone is turned on in the menu. */
    private var phoneServer: PhoneServer? = null
    private var isOnScreen = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        storage = GameStorage(this)
        session = GameSession(
            rules = GameRules(RandomDice()),
            savedGame = storage.loadGame(),
            savedColors = storage.loadGameColors(),
            isSoundOn = storage.loadSoundOn(),
            isPhoneOn = storage.loadPhoneOn(),
            playerCount = storage.loadPlayerCount(),
            chosenColors = storage.loadChosenColors(),
            onQuit = ::finish,
        )
        sounds = SoundPlayer(this)
        gameView = GameView(this, session, sounds, ::updatePhone)
        setContentView(gameView)
        gameView.requestFocus()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                gameView::back,
            )
        }
    }

    override fun onStart() {
        super.onStart()
        isOnScreen = true
        updatePhone()
    }

    override fun onPause() {
        super.onPause()
        storage.save(session)
    }

    override fun onStop() {
        super.onStop()
        // Coming back from the TV home screen starts in the main menu, like a fresh start.
        isOnScreen = false
        gameView.showMainMenu()
        updatePhone()
    }

    override fun onDestroy() {
        super.onDestroy()
        sounds.release()
    }

    /** Starts or stops the server when needed and sends the phone what changed in the game. */
    private fun updatePhone() {
        val isWanted = isOnScreen && session.isPhoneOn
        if (!isWanted) {
            phoneServer?.stop()
            phoneServer = null
            gameView.phoneAddress = null
            return
        }
        val server = phoneServer ?: startPhoneServer().also { phoneServer = it }
        server.publish(gameView.phoneState())
    }

    private fun startPhoneServer(): PhoneServer {
        val page = resources.openRawResource(R.raw.phone).use { it.readBytes() }
        lateinit var server: PhoneServer
        server = PhoneServer(page) { action, version ->
            runOnUiThread {
                // A late or repeated tap meant something that is no longer on the screen.
                if (server === phoneServer && version == server.version) gameView.pressOnPhone(action)
            }
        }
        server.start { port ->
            val host = PhoneServer.localAddress()
            runOnUiThread {
                if (server === phoneServer && port != null && host != null) gameView.phoneAddress = "$host:$port"
            }
        }
        return server
    }

    /** Only called before Android 13. Newer versions use the callback registered above. */
    @Suppress("OVERRIDE_DEPRECATION")
    @SuppressLint("GestureBackNavigation", "MissingSuperCall")
    override fun onBackPressed() = gameView.back()
}
