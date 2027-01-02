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
import java.security.SecureRandom
import kotlin.random.asKotlinRandom

class MainActivity : Activity() {
    private lateinit var storage: GameStorage
    private lateinit var roster: PhoneRoster
    private lateinit var session: GameSession
    private lateinit var gameView: GameView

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
        session = GameSession(rules, roster, storage.savedGame, onQuit = ::finish)
        gameView = GameView(this, session, ::showChanges)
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

    /** Something changed on the phones, or may have. */
    private fun phonesChanged() {
        if (phoneServer == null) return
        session.updatePhones()
        gameView.refresh()
        gameView.removeCallbacks(checkPhones)
        gameView.postDelayed(checkPhones, CHECK_TIME)
    }

    /** Called after every change on the TV. Saves it and sends each phone what belongs to it. */
    private fun showChanges() {
        storage.save(session, roster)
        phoneServer?.publish(
            PhoneState.encodePublic(session),
            session.privateViews.mapValues { PhoneState.encodePrivate(it.value) },
        )
    }

    private fun startPhoneServer(): PhoneServer {
        val page = resources.openRawResource(R.raw.phone).use { it.readBytes() }
        lateinit var server: PhoneServer
        server = PhoneServer(page, roster) {
            runOnUiThread { if (server === phoneServer) phonesChanged() }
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

    private companion object {
        const val CHECK_TIME = 5_000L
    }
}
