package en.hiddenbadge.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Typeface
import android.view.KeyEvent
import android.view.View
import en.hiddenbadge.R
import en.hiddenbadge.remote.QrCode
import en.hiddenbadge.rules.PublicPlayer
import en.hiddenbadge.rules.PublicView
import en.hiddenbadge.rules.Role
import kotlin.math.floor

/**
 * Draws the menus and the table in plain boxes, and passes remote control buttons to [session].
 *
 * Everything that is drawn is prepared in [refresh], so that nothing is allocated in [onDraw].
 */
@SuppressLint("ViewConstructor") // Never inflated from XML.
class GameView(
    context: Context,
    private val session: GameSession,
    private val onChange: () -> Unit,
) : View(context) {

    /** One seat before the game or one player at the table. An empty text is not drawn. */
    private data class Box(
        val name: String,
        val tag: String = "",
        val line: String = "",
        val corner: String = "",
        val lives: Int = 0,
        val maxLives: Int = 0,
        val isOnTurn: Boolean = false,
        val isWaitedFor: Boolean = false,
        val isDim: Boolean = false,
    )

    /** All that the screen shows. */
    private data class Screen(
        val title: String,
        val hint: String = "",
        val note: String = "",
        val menuItems: List<String> = emptyList(),
        val selected: Int = 0,
        val isSetting: Boolean = false,
        val boxes: List<Box> = emptyList(),
        val deck: String = "",
        val discard: String = "",
    )

    private var screen = Screen("")
    private val allowScreensaver = Runnable { keepScreenOn = false }
    private val hideNotice = Runnable {
        session.clearNotice()
        refresh()
    }

    private val panelPaint = fillPaint(context.getColor(R.color.panel))
    private val activePaint = fillPaint(context.getColor(R.color.panel_active))
    private val cardPaint = fillPaint(context.getColor(R.color.card))
    private val inkPaint = Paint().apply { color = context.getColor(R.color.ink) }
    private val lifePaint = fillPaint(context.getColor(R.color.life))
    private val lostLifePaint = strokePaint(context.getColor(R.color.text_dim))
    private val turnPaint = strokePaint(context.getColor(R.color.highlight))
    private val waitingPaint = strokePaint(context.getColor(R.color.waiting))

    private val titlePaint = textPaint(context.getColor(R.color.text), bold = true)
    private val namePaint = textPaint(context.getColor(R.color.text), bold = true)
    private val textPaint = textPaint(context.getColor(R.color.text_dim), bold = false)
    private val darkTextPaint = textPaint(context.getColor(R.color.ink), bold = true)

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
        session.back()
        pressed()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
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
        pressed()
        return true
    }

    private fun pressed() {
        holdScreensaver()
        refresh()
    }

    /** Must be called after every change of the session or the phones. */
    fun refresh() {
        val newScreen = readScreen()
        if (newScreen != screen) {
            screen = newScreen
            holdScreensaver()
            invalidate()
        }
        removeCallbacks(hideNotice)
        if (session.movedSeat != null) postDelayed(hideNotice, NOTICE_TIME)
        onChange()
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
                boxes = session.lobbySeats.mapIndexed { index, seat ->
                    if (seat == null) {
                        Box(text(R.string.seat_free), isDim = true)
                    } else {
                        val ready = text(if (seat.isReady) R.string.seat_ready else R.string.seat_not_ready)
                        Box(seat.name.ifEmpty { text(R.string.player_number, index + 1) }, tag = ready, isOnTurn = seat.isReady)
                    }
                },
            )
            Menu.CONFIRM -> {
                val move = session.menuItems.firstNotNullOf { (it as? MenuItem.ConfirmMove)?.request }
                Screen(
                    title = text(R.string.confirm_title, nameOf(move.seat), move.code),
                    hint = text(R.string.confirm_hint),
                    menuItems = items,
                    selected = session.selectedMenuIndex,
                )
            }
            Menu.MAIN, Menu.PAUSE -> Screen(
                title = text(if (session.menu == Menu.MAIN) R.string.app_name else R.string.menu_paused),
                menuItems = items,
                selected = session.selectedMenuIndex,
            )
            null -> readTable(checkNotNull(table), session.movedSeat?.let { text(R.string.moved_note, nameOf(it)) } ?: note)
        }
    }

    private fun readTable(table: PublicView, note: String): Screen {
        val others = table.waitingFor.filter { it != table.current }
        return Screen(
            title = text(R.string.table_turn, nameOf(table.current + 1)),
            hint = others.joinToString { text(R.string.table_waiting, nameOf(it + 1)) },
            note = note,
            deck = text(R.string.table_deck, table.deckCount),
            discard = text(R.string.table_discard, table.discardCount),
            boxes = table.players.mapIndexed { index, player -> readPlayer(table, index, player) },
        )
    }

    private fun readPlayer(table: PublicView, index: Int, player: PublicPlayer): Box {
        val isOnTurn = index == table.current
        val distance = player.distance
        return Box(
            name = nameOf(index + 1),
            tag = player.role?.let { text(roleText(it)) }.orEmpty(),
            line = when {
                player.isOut -> text(R.string.box_out)
                isOnTurn -> text(R.string.box_turn) + " · " + text(R.string.box_reach, player.reach)
                else -> listOfNotNull(
                    text(R.string.box_waiting).takeIf { index in table.waitingFor },
                    distance?.let { text(R.string.box_distance, it) },
                ).joinToString(" · ")
            },
            corner = if (player.isOut) "" else text(R.string.box_cards, player.handCount),
            lives = player.lives,
            maxLives = if (player.isOut) 0 else player.maxLives,
            isOnTurn = isOnTurn,
            isWaitedFor = !isOnTurn && index in table.waitingFor,
            isDim = player.isOut,
        )
    }

    private fun nameOf(seat: Int): String =
        session.names[seat - 1].ifEmpty { text(R.string.player_number, seat) }

    private fun text(id: Int, vararg values: Any): String = context.getString(id, *values)

    private fun roleText(role: Role): Int = when (role) {
        Role.MARSHAL -> R.string.role_marshal
        Role.RANGER -> R.string.role_ranger
        Role.BANDIT -> R.string.role_bandit
        Role.DRIFTER -> R.string.role_drifter
    }

    private fun menuText(item: MenuItem): String = when (item) {
        MenuItem.Continue -> text(R.string.menu_continue)
        MenuItem.NewGame -> text(R.string.menu_new_game)
        MenuItem.Players -> text(R.string.menu_players, session.playerCount)
        MenuItem.MainMenu -> text(R.string.menu_main)
        MenuItem.Quit -> text(R.string.menu_quit)
        MenuItem.Back -> text(R.string.menu_back)
        is MenuItem.Move -> text(R.string.menu_move, nameOf(item.request.seat), item.request.code)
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
        lostLifePaint.strokeWidth = 3 * unit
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

        val isLobby = screen.boxes.isNotEmpty()
        val right = width - marginX
        val center = (split + right) / 2
        val step = 88 * unit
        val rows = screen.menuItems.size + screen.boxes.size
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
        for (index in screen.boxes.indices) {
            drawSeat(canvas, screen.boxes[index], split, top, right)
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

    private fun drawSeat(canvas: Canvas, box: Box, left: Float, top: Float, right: Float) {
        val bottom = top + 70 * unit
        val corner = 18 * unit
        canvas.drawRoundRect(left, top, right, bottom, corner, corner, panelPaint)
        if (box.isOnTurn) canvas.drawRoundRect(left, top, right, bottom, corner, corner, turnPaint)
        val middle = (left + right) / 2
        drawLeft(canvas, box.name, left + 28 * unit, top + 48 * unit, middle - left, if (box.isDim) textPaint else namePaint)
        drawRight(canvas, box.tag, right - 28 * unit, top + 46 * unit, right - middle - 56 * unit, textPaint)
    }

    /** Clockwise: the first players in the top row, the others in the bottom one from right to left. */
    private fun drawTable(canvas: Canvas) {
        val count = screen.boxes.size
        val inTopRow = count / 2
        val boxHeight = 300 * unit
        val bottomRow = height - marginY - boxHeight
        for (index in 0 until inTopRow) drawPlayer(canvas, screen.boxes[index], index, inTopRow, marginY, boxHeight)
        for (index in inTopRow until count) {
            drawPlayer(canvas, screen.boxes[index], count - 1 - index, count - inTopRow, bottomRow, boxHeight)
        }

        val center = width / 2f
        val middle = height / 2f
        val side = 330 * unit
        val space = width - 2 * (marginX + side)
        val hasNote = screen.note.isNotEmpty()
        drawFitted(canvas, screen.title, center, middle - (if (hasNote) 40 else 5) * unit, space, titlePaint)
        canvas.drawText(screen.hint, center, middle + (if (hasNote) 15 else 50) * unit, textPaint)
        if (hasNote) {
            val top = middle + 42 * unit
            canvas.drawRoundRect(marginX + side, top, width - marginX - side, top + 62 * unit, 31 * unit, 31 * unit, cardPaint)
            darkTextPaint.textSize = 31 * unit
            drawFitted(canvas, screen.note, center, top + 42 * unit, space - 60 * unit, darkTextPaint)
            darkTextPaint.textSize = 36 * unit
        }
        drawLeft(canvas, screen.deck, marginX, middle + 12 * unit, side, namePaint)
        drawRight(canvas, screen.discard, width - marginX, middle + 12 * unit, side, namePaint)
    }

    private fun drawPlayer(canvas: Canvas, box: Box, column: Int, columns: Int, top: Float, boxHeight: Float) {
        val gap = 20 * unit
        val boxWidth = (width - 2 * marginX - (columns - 1) * gap) / columns
        val left = marginX + column * (boxWidth + gap)
        val right = left + boxWidth
        val bottom = top + boxHeight
        val corner = 24 * unit
        canvas.drawRoundRect(left, top, right, bottom, corner, corner, if (box.isOnTurn) activePaint else panelPaint)
        if (box.isOnTurn) canvas.drawRoundRect(left, top, right, bottom, corner, corner, turnPaint)
        if (box.isWaitedFor) canvas.drawRoundRect(left, top, right, bottom, corner, corner, waitingPaint)

        val inset = 26 * unit
        val textWidth = boxWidth - 2 * inset
        drawLeft(canvas, box.name, left + inset, top + 58 * unit, textWidth, if (box.isDim) textPaint else namePaint)
        drawLeft(canvas, box.tag, left + inset, top + 108 * unit, textWidth, textPaint)
        for (life in 0 until box.maxLives) {
            val x = left + inset + life * 34 * unit
            val paint = if (life < box.lives) lifePaint else lostLifePaint
            canvas.drawRoundRect(x, top + 142 * unit, x + 24 * unit, top + 176 * unit, 8 * unit, 8 * unit, paint)
        }
        drawRight(canvas, box.corner, right - inset, top + 170 * unit, textWidth - 175 * unit, textPaint)
        drawLeft(canvas, box.line, left + inset, bottom - 30 * unit, textWidth, textPaint)
    }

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
