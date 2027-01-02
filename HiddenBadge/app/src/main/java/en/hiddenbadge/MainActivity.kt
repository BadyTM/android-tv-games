package en.hiddenbadge

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.window.OnBackInvokedDispatcher
import en.hiddenbadge.remote.PhoneRoster
import en.hiddenbadge.remote.PhoneServer
import en.hiddenbadge.remote.PhoneState
import en.hiddenbadge.rules.GameRules
import en.hiddenbadge.rules.RandomChance
import en.hiddenbadge.ui.GameSession
import en.hiddenbadge.ui.GameView
import en.hiddenbadge.ui.SoundPlayer
import java.security.SecureRandom
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.random.asKotlinRandom

class MainActivity : Activity() {
    private lateinit var storage: GameStorage
    private lateinit var roster: PhoneRoster
    private lateinit var session: GameSession
    private lateinit var gameView: GameView
    private lateinit var sounds: SoundPlayer

    /** Runs only while the game is on screen. */
    private var phoneServer: PhoneServer? = null

    /** Phones that went away and requests that are too old make no noise, so they are looked for. */
    private val checkPhones = Runnable { phonesChanged() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        storage = GameStorage(this)
        roster = storage.createRoster()
        // Nobody can work out the order of the deck from the cards in their hand.
        val rules = GameRules(RandomChance(SecureRandom().asKotlinRandom()))
        session = GameSession(rules, roster, storage.savedGame, storage.isSoundOn, onQuit = ::finish)
        sounds = SoundPlayer(this)
        gameView = GameView(this, session, sounds, ::showChanges)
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
        phoneServer = startPhoneServer()
        phonesChanged()
    }

    override fun onStop() {
        super.onStop()
        // Coming back from the TV home screen starts in the main menu, like a fresh start.
        gameView.removeCallbacks(checkPhones)
        phoneServer?.stop()
        phoneServer = null
        gameView.phoneAddress = null
        session.showMainMenu()
        gameView.refresh()
    }

    override fun onDestroy() {
        super.onDestroy()
        sounds.release()
    }

    /** Something changed on the phones, or may have. */
    private fun phonesChanged() {
        if (phoneServer == null) return
        session.updatePhones()
        gameView.refresh()
        gameView.removeCallbacks(checkPhones)
        gameView.postDelayed(checkPhones, CHECK_TIME)
    }

    /**
     * Called after every change. Saves it and sends each phone what belongs to it, but not before the TV
     * has shown what happened.
     */
    private fun showChanges(isShown: Boolean) {
        storage.save(session, roster)
        if (!isShown) return
        phoneServer?.publish(PhoneState.encodePublic(session), PhoneState.encodePrivate(session))
    }

    private fun startPhoneServer(): PhoneServer {
        val page = resources.openRawResource(R.raw.phone).use { it.readBytes() }
        lateinit var server: PhoneServer
        server = PhoneServer(
            page,
            roster,
            onAct = { id, questionNumber, action ->
                waitForUi {
                    (server === phoneServer && session.act(id, questionNumber, action)).also { if (it) phonesChanged() }
                }
            },
            onChange = { runOnUiThread { if (server === phoneServer) phonesChanged() } },
        )
        server.start { port ->
            val host = PhoneServer.localAddress()
            runOnUiThread {
                if (server === phoneServer && port != null && host != null) gameView.phoneAddress = "$host:$port"
            }
        }
        return server
    }

    /** Runs [action] on the UI thread, where the whole game lives. False when it cannot be done soon. */
    private fun waitForUi(action: () -> Boolean): Boolean {
        val task = FutureTask(action)
        runOnUiThread(task)
        return try {
            task.get(ACT_TIME, TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            // Once it has started, it must finish and the phone gets a new state.
            !task.cancel(false)
        }
    }

    /** Only called before Android 13. Newer versions use the callback registered above. */
    @Suppress("OVERRIDE_DEPRECATION")
    @SuppressLint("GestureBackNavigation", "MissingSuperCall")
    override fun onBackPressed() = gameView.back()

    private companion object {
        const val CHECK_TIME = 5_000L

        /** Shorter than the page waits for an answer. */
        const val ACT_TIME = 2_000L
    }
}
