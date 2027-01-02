package en.hiddenbadge.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import en.hiddenbadge.R
import en.hiddenbadge.remote.QrCode
import en.hiddenbadge.rules.CardKind
import en.hiddenbadge.rules.PublicPlayer
import en.hiddenbadge.rules.PublicView
import en.hiddenbadge.rules.Role
import en.hiddenbadge.rules.face
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

/**
 * Draws the menus and the table, and passes remote control buttons to [session].
 *
 * Everything that is drawn is prepared in [refresh], so that nothing is allocated in [onDraw].
 */
@SuppressLint("ViewConstructor") // Never inflated from XML.
class GameView(
    context: Context,
    private val session: GameSession,
    private val sounds: SoundPlayer,
    private val onChange: (isShown: Boolean) -> Unit,
) : View(context) {

    /** One seat before the game. */
    private data class Seat(val name: String, val tag: String = "", val isReady: Boolean = false)

    /** Equipment in front of a player. [reach] is empty for everything that is not a weapon. */
    private data class Chip(val kind: CardKind, val name: String, val reach: String)

    /** One player at the table. An empty text is not drawn. */
    private data class Box(
        val name: String,
        val badge: String,
        val person: String,
        val personWithPower: String,
        val line: String,
        val cards: String,
        val lives: Int,
        val maxLives: Int,
        val chips: List<Chip>,
        val isMarshal: Boolean,
        val isOnTurn: Boolean,
        val isWaitedFor: Boolean,
        val isInReach: Boolean,
        val isOut: Boolean,
    )

    /** All that the screen shows. */
    private data class Screen(
        val title: String,
        val hint: String = "",
        val note: String = "",
        val menuItems: List<String> = emptyList(),
        val selected: Int = 0,
        val isSetting: Boolean = false,
        val seats: List<Seat> = emptyList(),
        val boxes: List<Box> = emptyList(),
        val log: List<String> = emptyList(),
        val market: List<Chip> = emptyList(),
        val deck: String = "",
        val discard: String = "",
        val discardTop: CardKind? = null,
    )

    /** A flying card. The text is its suit and value, or empty. Without a kind only its back is seen. */
    private class FlyingCard(val kind: CardKind?, val face: String)

    /** One thing that happened, ready to be drawn. */
    private class Scene(val screen: Screen, val look: MomentLook, val cards: List<FlyingCard>)

    private val animation = GameAnimation<Scene>({ it.look.time }) { playSound(it.look.sound) }
    private val animate = Runnable { goOn() }

    /** The table as it was shown last, to know what is new. */
    private var shownTable: PublicView? = null

    private var screen = Screen("")
    private val allowScreensaver = Runnable { keepScreenOn = false }
    private val hideNotice = Runnable {
        session.clearNotice()
        refresh()
    }

    private val panelPaint = fillPaint(context.getColor(R.color.panel))
    private val activePaint = fillPaint(context.getColor(R.color.panel_active))
    private val cardPaint = fillPaint(context.getColor(R.color.card))
    private val dangerPaint = fillPaint(context.getColor(R.color.card_danger))
    private val badgePaint = fillPaint(context.getColor(R.color.highlight))
    private val waitingBadgePaint = fillPaint(context.getColor(R.color.waiting))
    private val inkPaint = Paint().apply { color = context.getColor(R.color.ink) }
    private val lifePaint = fillPaint(context.getColor(R.color.life))
    private val lostLifePaint = strokePaint(context.getColor(R.color.text_dim))
    private val turnPaint = strokePaint(context.getColor(R.color.highlight))
    private val waitingPaint = strokePaint(context.getColor(R.color.waiting))

    private val titlePaint = textPaint(context.getColor(R.color.text), bold = true)
    private val namePaint = textPaint(context.getColor(R.color.text), bold = true)
    private val textPaint = textPaint(context.getColor(R.color.text_dim), bold = false)
    private val darkTextPaint = textPaint(context.getColor(R.color.ink), bold = true)
    private val chipPaint = textPaint(context.getColor(R.color.ink), bold = true)
    private val facePaint = textPaint(context.getColor(R.color.ink), bold = true)
    private val hintPaint = textPaint(context.getColor(R.color.waiting), bold = false)

    private val hurtPaint = strokePaint(context.getColor(R.color.life))

    private val darkIcons = CardKind.entries.associateWith { icon(it.look.icon, R.color.ink) }
    private val starIcon = icon(R.drawable.icon_star, R.color.highlight)
    private val handIcon = icon(R.drawable.icon_hand, R.color.text)
    private val inReachIcon = icon(R.drawable.icon_fire, R.color.text)

    private val tableText = TableText(context) { nameOf(it + 1) }
    private val deckLabel = context.getString(R.string.table_deck)
    private val discardLabel = context.getString(R.string.table_discard)

    private var qrCode: QrCode? = null

    /** Where to open the page on a phone, or null when it is not available. */
    var phoneAddress: String? = null
        set(value) {
            field = value
            qrCode = value?.let { QrCode("http://$it") }
            invalidate()
        }

    private var marginX = 0f
    private var marginY = 0f

    /** Everything is measured in thousandths of the height. */
    private var unit = 0f

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        defaultFocusHighlightEnabled = false
    }

    // Input

    fun back() {
        // Nobody should miss who has won.
        val isOnlySkipping = animation.isRunning && session.publicView?.winner != null
        animation.skip()
        if (!isOnlySkipping) session.back()
        pressed()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (animation.isRunning && keyCode in SKIP_KEYS) {
            if (event.repeatCount == 0) {
                animation.skip()
                pressed()
            }
            return true
        }
        val wasSoundOn = session.isSoundOn
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER ->
                // A held button must not confirm the next question too.
                if (event.repeatCount == 0) session.ok()
            KeyEvent.KEYCODE_DPAD_LEFT -> session.left()
            KeyEvent.KEYCODE_DPAD_RIGHT -> session.right()
            KeyEvent.KEYCODE_DPAD_UP -> session.menuUp()
            KeyEvent.KEYCODE_DPAD_DOWN -> session.menuDown()
            else -> return super.onKeyDown(keyCode, event)
        }
        if (session.isSoundOn && !wasSoundOn) playSound(Sound.HEAL)
        pressed()
        return true
    }

    private fun pressed() {
        holdScreensaver()
        refresh()
    }

    /** Must be called after every change of the session or the phones. */
    fun refresh() {
        val moments = session.takeMoments()
        if (session.isMenuOpen) animation.skip() else animation.add(moments.map(::readScene), SystemClock.uptimeMillis())
        showNow()
    }

    /** Draws what is to be seen now and plans when to look again. */
    private fun showNow() {
        val newScreen = animation.current?.screen ?: readScreen()
        if (newScreen != screen) {
            screen = newScreen
            holdScreensaver()
        }
        invalidate()
        removeCallbacks(animate)
        if (animation.isRunning) goOnLater() else tellWhatIsNew()
        removeCallbacks(hideNotice)
        if (session.movedSeat != null) postDelayed(hideNotice, NOTICE_TIME)
        onChange(!animation.isRunning)
    }

    private fun goOn() {
        if (animation.update(SystemClock.uptimeMillis())) {
            showNow()
        } else {
            invalidate()
            goOnLater()
        }
    }

    /** Redraws all the time only while something moves. */
    private fun goOnLater() {
        val now = SystemClock.uptimeMillis()
        if (animation.movement(now) < 1f) postOnAnimation(animate) else postDelayed(animate, animation.timeLeft(now))
    }

    private fun tellWhatIsNew() {
        if (session.isMenuOpen) return
        val table = session.publicView ?: return
        val old = shownTable
        shownTable = table
        if (table.winner != null && old?.winner == null) {
            playSound(Sound.WIN)
        } else if (table.winner == null && table.current != old?.current) {
            playSound(Sound.TURN)
        }
    }

    private fun playSound(sound: Sound) {
        if (session.isSoundOn) sounds.play(sound)
    }

    /**
     * The TV does not notice taps on phones, so its screensaver would start in the middle of a game.
     * It is allowed again when nothing has happened for a while.
     */
    private fun holdScreensaver() {
        keepScreenOn = true
        removeCallbacks(allowScreensaver)
        postDelayed(allowScreensaver, if (session.isMenuOpen) AWAKE_TIME_IN_MENU else AWAKE_TIME_IN_GAME)
    }

    // What to show

    private fun readScreen(): Screen {
        val table = session.publicView
        val items = session.menuItems.map(::menuText)
        val request = session.moveRequests.firstOrNull()
        val note = if (request == null) "" else text(R.string.move_note, request.code, nameOf(request.seat))
        return when (session.menu) {
            Menu.LOBBY -> Screen(
                title = text(R.string.app_name),
                hint = text(R.string.lobby_hint),
                menuItems = items,
                selected = session.selectedMenuIndex,
                isSetting = session.menuItems[session.selectedMenuIndex] == MenuItem.Players,
                seats = session.lobbySeats.mapIndexed { index, seat ->
                    if (seat == null) {
                        Seat(text(R.string.seat_free))
                    } else {
                        val ready = text(if (seat.isReady) R.string.seat_ready else R.string.seat_not_ready)
                        Seat(seat.name.ifEmpty { text(R.string.player_number, index + 1) }, tag = ready, isReady = seat.isReady)
                    }
                },
            )
            Menu.CONFIRM -> {
                val (title, hint) = when (val item = session.menuItems.last()) {
                    is MenuItem.ConfirmMove ->
                        text(R.string.confirm_title, nameOf(item.request.seat), item.request.code) to text(R.string.confirm_hint)
                    is MenuItem.ConfirmLeave ->
                        text(R.string.leave_confirm_title, nameOf(item.seat)) to text(R.string.leave_confirm_hint)
                    else -> error("Nothing to confirm")
                }
                Screen(title, hint, menuItems = items, selected = session.selectedMenuIndex)
            }
            Menu.MAIN, Menu.PAUSE, Menu.LEAVE -> Screen(
                title = text(
                    when (session.menu) {
                        Menu.MAIN -> R.string.app_name
                        Menu.LEAVE -> R.string.leave_title
                        else -> R.string.menu_paused
                    },
                ),
                menuItems = items,
                selected = session.selectedMenuIndex,
                isSetting = session.menuItems[session.selectedMenuIndex] == MenuItem.Sound,
            )
            null -> readTable(checkNotNull(table), session.movedSeat?.let { text(R.string.moved_note, nameOf(it)) } ?: note)
        }
    }

    private fun readScene(moment: Moment): Scene {
        val look = moment.event.look
        val table = moment.table.copy(waitingFor = emptyList(), market = emptyList())
        val scene = readTable(table, note = "").copy(title = tableText.event(moment.event).orEmpty(), hint = "", log = emptyList())
        return Scene(scene, look, look.cards.map { FlyingCard(it?.kind, if (look.isFlip) it?.face.orEmpty() else "") })
    }

    private fun readTable(table: PublicView, note: String) = Screen(
        title = tableText.title(table),
        hint = tableText.hint(table),
        note = if (table.winner == null) note else text(R.string.table_new_game),
        boxes = table.players.mapIndexed { index, player -> readPlayer(table, index, player) },
        log = session.log.mapNotNull(tableText::event),
        market = table.market.map { Chip(it.kind, tableText.nameOf(it.kind), reach = "") },
        deck = table.deckCount.toString(),
        discard = table.discardCount.toString(),
        discardTop = table.discardTop?.kind,
    )

    private fun readPlayer(table: PublicView, index: Int, player: PublicPlayer): Box {
        val isOver = table.winner != null
        val isOnTurn = !isOver && index == table.current
        val isWaitedFor = index in table.waitingFor && (!isOnTurn || table.inPlay != null || player.lives == 0)
        val distance = player.distance.takeIf { !isOver }
        // The star says who is the Marshal.
        val role = player.role?.takeIf { it != Role.MARSHAL }?.let(tableText::nameOf)
        val person = listOfNotNull(role, player.character?.let { text(it.look.name) }).joinToString(" · ")
        return Box(
            name = nameOf(index + 1),
            badge = when {
                index in table.winners -> text(R.string.box_winner)
                isWaitedFor -> text(R.string.box_waiting)
                isOnTurn -> text(R.string.box_turn)
                else -> ""
            },
            person = person,
            personWithPower = listOfNotNull(person, player.character?.let { text(it.look.power) }).joinToString(" · "),
            line = when {
                player.isOut -> text(R.string.box_out)
                isOnTurn -> text(R.string.box_reach, player.reach)
                distance != null -> text(R.string.box_distance, distance)
                else -> ""
            },
            cards = if (player.isOut) "" else player.handCount.toString(),
            lives = player.lives,
            maxLives = if (player.isOut) 0 else player.maxLives,
            chips = player.table.map { Chip(it.kind, tableText.nameOf(it.kind), it.kind.reach?.toString().orEmpty()) },
            isMarshal = player.role == Role.MARSHAL,
            isOnTurn = isOnTurn,
            isWaitedFor = isWaitedFor,
            isInReach = distance != null && distance <= table.players[table.current].reach,
            isOut = player.isOut,
        )
    }

    private fun nameOf(seat: Int): String =
        session.names[seat - 1].ifEmpty { text(R.string.player_number, seat) }

    private fun text(id: Int, vararg values: Any): String = context.getString(id, *values)

    private fun menuText(item: MenuItem): String = when (item) {
        MenuItem.Continue -> text(R.string.menu_continue)
        MenuItem.NewGame -> text(R.string.menu_new_game)
        MenuItem.Players -> text(R.string.menu_players, session.playerCount)
        MenuItem.Sound -> text(if (session.isSoundOn) R.string.menu_sound_on else R.string.menu_sound_off)
        MenuItem.MainMenu -> text(R.string.menu_main)
        MenuItem.Quit -> text(R.string.menu_quit)
        MenuItem.Back -> text(R.string.menu_back)
        is MenuItem.Move -> text(R.string.menu_move, nameOf(item.request.seat), item.request.code)
        MenuItem.SomebodyLeaves -> text(R.string.menu_somebody_leaves)
        is MenuItem.Leave -> nameOf(item.seat)
        is MenuItem.ConfirmLeave -> text(R.string.menu_leave, nameOf(item.seat))
        is MenuItem.ConfirmMove -> text(R.string.menu_move, nameOf(item.request.seat), item.request.code)
    }

    // Drawing

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        marginX = w * SCREEN_MARGIN
        marginY = h * SCREEN_MARGIN
        unit = h / 1000f
        titlePaint.textSize = 48 * unit
        namePaint.textSize = 38 * unit
        textPaint.textSize = 31 * unit
        darkTextPaint.textSize = 36 * unit
        chipPaint.textSize = 31 * unit
        hintPaint.textSize = 34 * unit
        facePaint.textSize = 44 * unit
        lostLifePaint.strokeWidth = 3 * unit
        hurtPaint.strokeWidth = 8 * unit
        turnPaint.strokeWidth = 6 * unit
        waitingPaint.strokeWidth = 6 * unit
        // Dashed, so that it does not differ from the turn by color alone.
        waitingPaint.pathEffect = DashPathEffect(floatArrayOf(14 * unit, 10 * unit), 0f)
    }

    override fun onDraw(canvas: Canvas) {
        if (screen.menuItems.isEmpty()) drawTable(canvas) else drawMenu(canvas)
    }

    private fun drawMenu(canvas: Canvas) {
        val split = marginX + 620 * unit
        drawPhoneAddress(canvas, marginX, split - 50 * unit)

        val isLobby = screen.seats.isNotEmpty()
        val right = width - marginX
        val center = (split + right) / 2
        val step = 88 * unit
        val rows = screen.menuItems.size + screen.seats.size
        var top = if (isLobby) marginY + 120 * unit else (height - rows * step) / 2 + 60 * unit
        if (!isLobby && screen.hint.isNotEmpty()) top += 30 * unit

        val titleY = top - (if (screen.hint.isEmpty()) 40 else 78) * unit
        drawFitted(canvas, screen.title, center, titleY, right - split, titlePaint)
        canvas.drawText(screen.hint, center, top - 28 * unit, textPaint)

        for (index in screen.menuItems.indices) {
            drawMenuItem(canvas, index, center, top, (right - split) / 2)
            top += step
        }
        top += 16 * unit
        for (index in screen.seats.indices) {
            drawSeat(canvas, screen.seats[index], split, top, right)
            top += 82 * unit
        }
    }

    private fun drawMenuItem(canvas: Canvas, index: Int, center: Float, top: Float, space: Float) {
        val isSelected = index == screen.selected
        // The selected item is also wider, so it does not stand out by color alone.
        val half = space * if (isSelected) 0.92f else 0.78f
        val bottom = top + 70 * unit
        val corner = 35 * unit
        canvas.drawRoundRect(center - half, top, center + half, bottom, corner, corner, if (isSelected) cardPaint else panelPaint)
        val baseline = top + 47 * unit
        drawFitted(canvas, screen.menuItems[index], center, baseline, (half - corner) * 2, if (isSelected) darkTextPaint else textPaint)
        if (isSelected && screen.isSetting) {
            canvas.drawText("◀", center - half + 50 * unit, baseline, darkTextPaint)
            canvas.drawText("▶", center + half - 50 * unit, baseline, darkTextPaint)
        }
    }

    private fun drawSeat(canvas: Canvas, seat: Seat, left: Float, top: Float, right: Float) {
        val bottom = top + 70 * unit
        val corner = 18 * unit
        canvas.drawRoundRect(left, top, right, bottom, corner, corner, panelPaint)
        if (seat.isReady) canvas.drawRoundRect(left, top, right, bottom, corner, corner, turnPaint)
        val middle = (left + right) / 2
        drawLeft(canvas, seat.name, left + 28 * unit, top + 48 * unit, middle - left, if (seat.tag.isEmpty()) textPaint else namePaint)
        drawRight(canvas, seat.tag, right - 28 * unit, top + 46 * unit, right - middle - 56 * unit, textPaint)
    }

    /** Clockwise: the first players in the top row, the others in the bottom one from right to left. */
    private fun drawTable(canvas: Canvas) {
        val scene = animation.current
        val movement = animation.movement(SystemClock.uptimeMillis())
        for (index in screen.boxes.indices) {
            val isHurt = index == scene?.look?.hurt
            if (!isHurt) {
                drawPlayer(canvas, index, isHurt = false)
                continue
            }
            canvas.save()
            canvas.translate(sin(movement * SHAKES) * (1 - movement) * 16 * unit, 0f)
            drawPlayer(canvas, index, isHurt = true)
            canvas.restore()
        }
        drawDeck(canvas)
        drawMiddle(canvas)
        if (scene != null) drawFlyingCards(canvas, scene, movement)
    }

    private fun isInTopRow(index: Int) = index < screen.boxes.size / 2

    private fun columnsOf(index: Int): Int {
        val inTopRow = screen.boxes.size / 2
        return if (isInTopRow(index)) inTopRow else screen.boxes.size - inTopRow
    }

    private fun boxWidth(index: Int): Float {
        val columns = columnsOf(index)
        return (width - 2 * marginX - (columns - 1) * BOX_GAP * unit) / columns
    }

    private fun boxLeft(index: Int): Float {
        val column = if (isInTopRow(index)) index else screen.boxes.size - 1 - index
        return marginX + column * (boxWidth(index) + BOX_GAP * unit)
    }

    private fun boxTop(index: Int): Float = if (isInTopRow(index)) marginY else height - marginY - BOX_HEIGHT * unit

    private fun centerX(place: Place): Float = when (place) {
        Place.Middle -> width / 2f
        Place.Deck -> marginX + PILE_WIDTH * unit / 2
        Place.Discard -> width - marginX - PILE_WIDTH * unit / 2
        is Place.Player -> boxLeft(place.index) + boxWidth(place.index) / 2
    }

    private fun centerY(place: Place): Float = when (place) {
        // Under the sentence.
        Place.Middle -> height / 2f + 34 * unit
        Place.Deck, Place.Discard -> height / 2f
        is Place.Player -> boxTop(place.index) + BOX_HEIGHT * unit / 2
    }

    /** They stay in the middle to be seen, but disappear when they get to somebody. */
    private fun drawFlyingCards(canvas: Canvas, scene: Scene, movement: Float) {
        val look = scene.look
        if (movement == 1f && look.to != Place.Middle) return
        val fromX = centerX(look.from)
        val fromY = centerY(look.from)
        val x = fromX + (centerX(look.to) - fromX) * movement
        val y = fromY + (centerY(look.to) - fromY) * movement
        val step = (PILE_WIDTH + 16) * unit
        var left = x - step * (scene.cards.size - 1) / 2
        for (index in scene.cards.indices) {
            drawFlyingCard(canvas, scene.cards[index], left, y)
            left += step
        }
    }

    private fun drawFlyingCard(canvas: Canvas, card: FlyingCard, x: Float, y: Float) {
        val half = PILE_WIDTH * unit / 2
        if (card.kind == null) return drawCardBack(canvas, x - half, y - 72 * unit)
        val corner = 14 * unit
        canvas.drawRoundRect(x - half, y - 72 * unit, x + half, y + 72 * unit, corner, corner, cardPaint)
        if (card.face.isEmpty()) {
            drawIcon(canvas, darkIcons.getValue(card.kind), x, y, 64 * unit)
        } else {
            canvas.drawText(card.face, x, y - 14 * unit, facePaint)
            drawIcon(canvas, darkIcons.getValue(card.kind), x, y + 34 * unit, 44 * unit)
        }
    }

    private fun drawCardBack(canvas: Canvas, left: Float, top: Float) {
        val right = left + PILE_WIDTH * unit
        val bottom = top + 144 * unit
        val corner = 14 * unit
        val edge = 7 * unit
        canvas.drawRoundRect(left, top, right, bottom, corner, corner, cardPaint)
        canvas.drawRoundRect(left + edge, top + edge, right - edge, bottom - edge, corner / 2, corner / 2, lifePaint)
    }

    /** The deck on the left and the discard pile with its top card on the right. */
    private fun drawDeck(canvas: Canvas) {
        val middle = height / 2f
        val cardWidth = PILE_WIDTH * unit
        val top = middle - 72 * unit
        val bottom = middle + 72 * unit
        val corner = 14 * unit
        val right = width - marginX
        drawCardBack(canvas, marginX, top)
        drawLeft(canvas, deckLabel, marginX + cardWidth + 16 * unit, middle - 8 * unit, 110 * unit, textPaint)
        drawLeft(canvas, screen.deck, marginX + cardWidth + 16 * unit, middle + 34 * unit, 110 * unit, namePaint)

        val kind = screen.discardTop
        if (kind == null) {
            canvas.drawRoundRect(right - cardWidth, top, right, bottom, corner, corner, lostLifePaint)
        } else {
            canvas.drawRoundRect(right - cardWidth, top, right, bottom, corner, corner, cardPaint)
            drawIcon(canvas, darkIcons.getValue(kind), right - cardWidth / 2, middle, 56 * unit)
        }
        drawRight(canvas, discardLabel, right - cardWidth - 16 * unit, middle - 8 * unit, 110 * unit, textPaint)
        drawRight(canvas, screen.discard, right - cardWidth - 16 * unit, middle + 34 * unit, 110 * unit, namePaint)
    }

    /** What is going on, and below it a note, the market or what has happened. */
    private fun drawMiddle(canvas: Canvas) {
        val center = width / 2f
        val side = 250 * unit
        val space = width - 2 * (marginX + side)
        val top = height / 2f - 110 * unit
        drawFitted(canvas, screen.title, center, top + 46 * unit, space, titlePaint)
        drawFitted(canvas, screen.hint, center, top + 88 * unit, space, hintPaint)
        val hasNote = screen.note.isNotEmpty()
        if (screen.market.isNotEmpty() && !hasNote) {
            drawMarket(canvas, center, top + 104 * unit, space)
            return
        }
        // A note takes the place of the two older lines.
        val lines = if (hasNote) 1 else 3
        val first = maxOf(0, screen.log.size - lines)
        for (index in first until screen.log.size) {
            val y = top + (131 + (index - first) * 38) * unit
            drawFitted(canvas, screen.log[index], center, y, space, textPaint)
        }
        if (hasNote) {
            val noteTop = top + 156 * unit
            canvas.drawRoundRect(marginX + side, noteTop, width - marginX - side, noteTop + 60 * unit, 30 * unit, 30 * unit, cardPaint)
            drawFitted(canvas, screen.note, center, noteTop + 41 * unit, space - 60 * unit, chipPaint)
        }
    }

    private fun drawMarket(canvas: Canvas, center: Float, top: Float, space: Float) {
        val gap = 12 * unit
        val count = screen.market.size
        val cardWidth = minOf(200 * unit, (space - (count - 1) * gap) / count)
        var left = center - (count * cardWidth + (count - 1) * gap) / 2
        for (index in 0 until count) {
            val card = screen.market[index]
            canvas.drawRoundRect(left, top, left + cardWidth, top + 112 * unit, 14 * unit, 14 * unit, cardPaint)
            drawIcon(canvas, darkIcons.getValue(card.kind), left + cardWidth / 2, top + 38 * unit, 48 * unit)
            drawFitted(canvas, card.name, left + cardWidth / 2, top + 97 * unit, cardWidth - 16 * unit, chipPaint)
            left += cardWidth + gap
        }
    }

    private fun drawPlayer(canvas: Canvas, index: Int, isHurt: Boolean) {
        val box = screen.boxes[index]
        val left = boxLeft(index)
        val right = left + boxWidth(index)
        val top = boxTop(index)
        val bottom = top + BOX_HEIGHT * unit
        val corner = 24 * unit
        canvas.drawRoundRect(left, top, right, bottom, corner, corner, if (box.isOnTurn) activePaint else panelPaint)
        if (isHurt) {
            canvas.drawRoundRect(left, top, right, bottom, corner, corner, hurtPaint)
        } else if (box.isWaitedFor) {
            canvas.drawRoundRect(left, top, right, bottom, corner, corner, waitingPaint)
        } else if (box.isOnTurn) {
            canvas.drawRoundRect(left, top, right, bottom, corner, corner, turnPaint)
        }

        val inset = 26 * unit
        val start = left + inset
        val end = right - inset
        var nameLeft = start
        var nameRight = end
        if (box.badge.isNotEmpty()) {
            val badgeWidth = chipPaint.measureText(box.badge) + 24 * unit
            nameRight = end - badgeWidth - 12 * unit
            val paint = if (box.isWaitedFor) waitingBadgePaint else badgePaint
            canvas.drawRoundRect(end - badgeWidth, top + 22 * unit, end, top + 64 * unit, 10 * unit, 10 * unit, paint)
            canvas.drawText(box.badge, end - badgeWidth / 2, top + 54 * unit, chipPaint)
        }
        if (box.isMarshal) {
            drawIcon(canvas, starIcon, start + 20 * unit, top + 42 * unit, 42 * unit)
            nameLeft += 50 * unit
        }
        drawLeft(canvas, box.name, nameLeft, top + 56 * unit, nameRight - nameLeft, if (box.isOut) textPaint else namePaint)
        val hasPower = !box.isOut && textPaint.measureText(box.personWithPower) <= end - start
        drawLeft(canvas, if (hasPower) box.personWithPower else box.person, start, top + 102 * unit, end - start, textPaint)
        for (life in 0 until box.maxLives) {
            val x = start + life * 34 * unit
            val paint = if (life < box.lives) lifePaint else lostLifePaint
            canvas.drawRoundRect(x, top + 126 * unit, x + 24 * unit, top + 160 * unit, 8 * unit, 8 * unit, paint)
        }
        if (box.cards.isNotEmpty()) {
            drawRight(canvas, box.cards, end, top + 157 * unit, 60 * unit, namePaint)
            drawIcon(canvas, handIcon, end - namePaint.measureText(box.cards) - 28 * unit, top + 143 * unit, 36 * unit)
        }
        drawChips(canvas, box.chips, start, end, top + 184 * unit)
        val lineY = bottom - 28 * unit
        drawLeft(canvas, box.line, start, lineY, end - start, textPaint)
        if (box.isInReach) {
            drawIcon(canvas, inReachIcon, start + textPaint.measureText(box.line) + 30 * unit, lineY - 11 * unit, 32 * unit)
        }
    }

    /** With names when they fit, otherwise only pictures, which get smaller when there are many. */
    private fun drawChips(canvas: Canvas, chips: List<Chip>, left: Float, right: Float, top: Float) {
        if (chips.isEmpty()) return
        val gap = 8 * unit
        val padding = 10 * unit
        val space = right - left - (chips.size - 1) * gap
        var named = 0f
        var short = 0f
        for (index in chips.indices) {
            named += chipWidth(chips[index], hasName = true)
            short += chipWidth(chips[index], hasName = false)
        }
        val hasNames = named <= space
        val scale = if (hasNames) 1f else minOf(1f, space / short)
        val middle = top + 34 * unit
        val half = 34 * unit
        var x = left
        for (index in chips.indices) {
            val chip = chips[index]
            val chipWidth = chipWidth(chip, hasNames) * scale
            val isDanger = chip.kind == CardKind.BOMB || chip.kind == CardKind.HANDCUFFS
            val paint = if (isDanger) dangerPaint else cardPaint
            canvas.drawRoundRect(x, middle - half, x + chipWidth, middle + half, 12 * unit, 12 * unit, paint)
            val iconSize = 44 * unit * scale
            drawIcon(canvas, darkIcons.getValue(chip.kind), x + padding * scale + iconSize / 2, middle, iconSize)
            val textLeft = x + padding * scale + iconSize + 6 * unit * scale
            if (hasNames) {
                drawLeft(canvas, chip.name, textLeft, middle + 11 * unit, chipWidth, chipPaint)
            }
            if (chip.reach.isNotEmpty()) {
                drawRight(canvas, chip.reach, x + chipWidth - padding * scale, middle + 11 * unit, 30 * unit, chipPaint)
            }
            x += chipWidth + gap
        }
    }

    private fun chipWidth(chip: Chip, hasName: Boolean): Float {
        var chipWidth = 64 * unit
        if (hasName) chipWidth += chipPaint.measureText(chip.name) + 8 * unit
        if (chip.reach.isNotEmpty()) chipWidth += chipPaint.measureText(chip.reach) + 8 * unit
        return chipWidth
    }

    private fun drawIcon(canvas: Canvas, icon: Drawable, x: Float, y: Float, size: Float) {
        val half = size / 2
        icon.setBounds((x - half).toInt(), (y - half).toInt(), (x + half).toInt(), (y + half).toInt())
        icon.draw(canvas)
    }

    private fun icon(id: Int, color: Int): Drawable =
        checkNotNull(context.getDrawable(id)).mutate().apply { setTint(context.getColor(color)) }

    /** QR code and address of the page. */
    private fun drawPhoneAddress(canvas: Canvas, left: Float, right: Float) {
        val center = (left + right) / 2
        val middle = height / 2f
        val corner = 24 * unit
        val code = qrCode
        val address = phoneAddress
        if (code == null || address == null) {
            canvas.drawRoundRect(left, middle - 80 * unit, right, middle + 80 * unit, corner, corner, panelPaint)
            canvas.drawText(noNetwork, center, middle + 12 * unit, textPaint)
            return
        }
        // Whole pixels, so that no thin lines show between the squares.
        val square = floor((right - left - 60 * unit) / (QrCode.SIZE + 2 * QR_BORDER))
        val size = square * (QrCode.SIZE + 2 * QR_BORDER)
        val codeLeft = floor(center - size / 2)
        val codeTop = floor(middle - size / 2)
        canvas.drawRoundRect(left, codeTop - 85 * unit, right, codeTop + size + 85 * unit, corner, corner, panelPaint)
        canvas.drawText(phoneHint, center, codeTop - 30 * unit, textPaint)
        canvas.drawRect(codeLeft, codeTop, codeLeft + size, codeTop + size, cardPaint)
        for (y in 0 until QrCode.SIZE) for (x in 0 until QrCode.SIZE) {
            if (!code.isDark(x, y)) continue
            val squareLeft = codeLeft + (x + QR_BORDER) * square
            val squareTop = codeTop + (y + QR_BORDER) * square
            canvas.drawRect(squareLeft, squareTop, squareLeft + square, squareTop + square, inkPaint)
        }
        canvas.drawText(address, center, codeTop + size + 52 * unit, textPaint)
    }

    private val phoneHint = context.getString(R.string.phone_hint)
    private val noNetwork = context.getString(R.string.phone_no_network)

    private fun drawLeft(canvas: Canvas, text: String, x: Float, y: Float, maxWidth: Float, paint: Paint) {
        paint.textAlign = Paint.Align.LEFT
        drawFitted(canvas, text, x, y, maxWidth, paint)
        paint.textAlign = Paint.Align.CENTER
    }

    private fun drawRight(canvas: Canvas, text: String, x: Float, y: Float, maxWidth: Float, paint: Paint) {
        paint.textAlign = Paint.Align.RIGHT
        drawFitted(canvas, text, x, y, maxWidth, paint)
        paint.textAlign = Paint.Align.CENTER
    }

    /** Text squeezed to [maxWidth] when it is longer. Keeps its height, so it stays readable. */
    private fun drawFitted(canvas: Canvas, text: String, x: Float, y: Float, maxWidth: Float, paint: Paint) {
        val textWidth = paint.measureText(text)
        if (textWidth > maxWidth) paint.textScaleX = maxWidth / textWidth
        canvas.drawText(text, x, y, paint)
        paint.textScaleX = 1f
    }

    private companion object {
        const val SCREEN_MARGIN = 0.05f

        // In units.
        const val BOX_HEIGHT = 325
        const val BOX_GAP = 20
        const val PILE_WIDTH = 105

        /** Three times there and back. */
        const val SHAKES = 6 * PI.toFloat()

        val SKIP_KEYS = setOf(
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
        )

        const val AWAKE_TIME_IN_GAME = 30 * 60_000L

        /** Longer than in a game without phones, because people are typing their names. */
        const val AWAKE_TIME_IN_MENU = 5 * 60_000L

        /** How long the TV tells that a player has moved to another phone. */
        const val NOTICE_TIME = 10_000L

        /** Light border that scanners need, in squares of the QR code. */
        const val QR_BORDER = 4

        fun fillPaint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

        fun strokePaint(color: Int) = fillPaint(color).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
        }

        fun textPaint(color: Int, bold: Boolean) = fillPaint(color).apply {
            textAlign = Paint.Align.CENTER
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
    }
}
