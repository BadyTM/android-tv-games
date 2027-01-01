package en.ludo.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import en.ludo.R
import en.ludo.remote.PhoneAction
import en.ludo.remote.PhoneState
import en.ludo.remote.QrCode
import en.ludo.rules.GameState
import en.ludo.rules.Move
import en.ludo.rules.PIECE_COUNTS
import en.ludo.rules.PLAYER_COUNTS
import en.ludo.rules.Seat
import en.ludo.rules.YARD
import en.ludo.rules.playerOf
import kotlin.math.floor

/**
 * Draws the game and passes remote control buttons to [session].
 * The background around the board is the window background.
 *
 * Loops in drawing code use indexes, because iterators would allocate on every frame.
 */
@SuppressLint("ViewConstructor") // Never inflated from XML.
class GameView(
    context: Context,
    private val session: GameSession,
    private val sounds: SoundPlayer,
    private val onChange: () -> Unit,
) : View(context) {

    private val animation = GameAnimation(::playSound)
    private val animationTick = Runnable(::tick)
    private val allowScreensaver = Runnable { keepScreenOn = false }

    private val boardPaint = fillPaint(context.getColor(R.color.board))
    private val fieldPaint = fillPaint(context.getColor(R.color.field))
    private val panelPaint = fillPaint(context.getColor(R.color.panel))
    private val dimPaint = fillPaint(context.getColor(R.color.dim))
    private val highlightColor = context.getColor(R.color.highlight)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val highlightPaint = strokePaint(highlightColor)
    private val highlightEdgePaint = strokePaint(context.getColor(R.color.line))
    private val ghostPaint = fillPaint(Color.TRANSPARENT)
    private val qrPaint = fillPaint(Color.BLACK)
    private val inkPaint = fillPaint(context.getColor(R.color.line))
    private val palettePaints = PieceColor.entries.map { fillPaint(context.getColor(it.colorRes)) }

    private val unusedPaint = fillPaint(context.getColor(R.color.unused))

    /** Paints of the running game, by seat. */
    private val seatPaints = Array(Seat.entries.size) { unusedPaint }

    private val trackPaint = strokePaint(context.getColor(R.color.line))
    private val outlinePaint = strokePaint(context.getColor(R.color.line))
    private val lightLinePaint = strokePaint(context.getColor(R.color.field))

    private val titlePaint = textPaint(context.getColor(R.color.field), bold = true)
    private val textPaint = textPaint(context.getColor(R.color.field), bold = false)
    private val darkSmallTextPaint = textPaint(context.getColor(R.color.line), bold = true)
    private val darkTextPaint = textPaint(context.getColor(R.color.line), bold = true)

    /** Names and win titles by player, made again when somebody changes their name. */
    private var shownNames: List<String> = emptyList()
    private var playerNames: List<String> = emptyList()
    private var winTexts: List<String> = emptyList()
    private val setupHintText = context.getString(R.string.setup_hint)
    private val paletteNames = PieceColor.entries.map { context.getString(it.nameRes) }
    private val promptTexts = Prompt.entries.map { context.getString(it.textRes) }
    private val hintTexts = Prompt.entries.map { context.getString(it.hintRes) }
    private val newGameText = context.getString(R.string.menu_new_game)
    private val playText = context.getString(R.string.menu_play)
    private val continueText = context.getString(R.string.menu_continue)
    private val mainMenuText = context.getString(R.string.menu_main)
    private val quitText = context.getString(R.string.menu_quit)
    private val playersTexts = PLAYER_COUNTS.map { context.getString(R.string.menu_players, it) }
    private val piecesTexts = PIECE_COUNTS.map { context.getString(R.string.menu_pieces, it) }
    private val soundOnText = context.getString(R.string.menu_sound_on)
    private val soundOffText = context.getString(R.string.menu_sound_off)
    private val phoneOnText = context.getString(R.string.menu_phone_on)
    private val phoneOffText = context.getString(R.string.menu_phone_off)
    private val phoneHintText = context.getString(R.string.phone_hint)
    private val noNetworkText = context.getString(R.string.phone_no_network)
    private val appName = context.getString(R.string.app_name)

    private var qrCode: QrCode? = null

    /** Where to open the page on a phone, or null when it is not available. */
    var phoneAddress: String? = null
        set(value) {
            field = value
            qrCode = value?.let { QrCode("http://$it") }
            invalidate()
        }

    /** The empty board, drawn once so that animations stay cheap on a weak GPU. */
    private var boardBitmap: Bitmap? = null
    private val trackPath = Path()
    /** A pawn centered on 0,0 for a cell of the current size. */
    private val pawnPath = Path()

    private var boardLeft = 0f
    private var boardTop = 0f
    private var boardSize = 0f

    /** Unit for everything except the fields and pieces on the board. */
    private var cellSize = 0f

    /** The board of the running game. Distance of its fields is smaller with more players. */
    private var geometry = BoardGeometry.of(session.state.board)
    private var fieldSize = 0f
    private var paintedColors: List<PieceColor> = emptyList()
    private var paintedPlayerCount = 0
    private var paintedPieceCount = 0
    private var margin = 0f
    private var panelWidth = 0f

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        defaultFocusHighlightEnabled = false
        updateNames()
    }

    // Input

    fun back() {
        // While the winning move is still shown, only skip to the win screen.
        val skipsToWinScreen = animation.isRunning && session.menu == Menu.END
        animation.finish()
        if (!skipsToWinScreen) session.back()
        refresh()
    }

    fun showMainMenu() {
        animation.finish()
        session.showMainMenu()
        refresh()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (animation.isRunning && isGameKey(keyCode)) {
            // The press only skips the animation, so that nobody confirms what they have not seen.
            if (event.repeatCount == 0) animation.finish()
            refresh()
            return true
        }
        val wasSoundOn = session.isSoundOn
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER ->
                // A held button must not play several turns.
                if (event.repeatCount == 0) pressOk()
            KeyEvent.KEYCODE_DPAD_LEFT -> session.left()
            KeyEvent.KEYCODE_DPAD_RIGHT -> session.right()
            KeyEvent.KEYCODE_DPAD_UP -> session.menuUp()
            KeyEvent.KEYCODE_DPAD_DOWN -> session.menuDown()
            else -> return super.onKeyDown(keyCode, event)
        }
        if (session.isSoundOn && !wasSoundOn) playSound(Sound.HOME)
        refresh()
        return true
    }

    /** A button on a phone. It only plays, menus belong to the remote. */
    fun pressOnPhone(action: PhoneAction) {
        if (animation.isRunning || session.isMenuOpen) return
        when (action) {
            PhoneAction.OK -> pressOk()
            PhoneAction.LEFT -> session.left()
            PhoneAction.RIGHT -> session.right()
        }
        refresh()
    }

    /** What the phones should show now. */
    fun phoneState(): String =
        PhoneState.encode(session, animation.isRunning) { palettePaints[it.ordinal].color }

    /** Must be called after every change of the session. */
    fun refresh() {
        if (session.names != shownNames) updateNames()
        val state = session.state
        if (session.gameColors != paintedColors || state.playerCount != paintedPlayerCount ||
            state.pieceCount != paintedPieceCount
        ) paintBoard()
        holdScreensaver()
        invalidate()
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

    private fun updateNames() {
        shownNames = session.names
        playerNames = shownNames.mapIndexed { index, name ->
            name.ifEmpty { context.getString(R.string.player_number, index + 1) }
        }
        winTexts = playerNames.map { context.getString(R.string.player_wins, it) }
    }

    private fun isGameKey(keyCode: Int): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
        KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> true
        else -> false
    }

    private fun pressOk() {
        val event = session.ok() ?: return
        animation.start(event, SystemClock.uptimeMillis())
        if (ValueAnimator.areAnimatorsEnabled()) postOnAnimation(animationTick) else animation.finish()
    }

    private fun tick() {
        if (!animation.isRunning) return
        animation.update(SystemClock.uptimeMillis())
        if (animation.isRunning) invalidate() else refresh()
        if (animation.isRunning) postOnAnimation(animationTick)
    }

    private fun playSound(sound: Sound) {
        if (session.isSoundOn) sounds.play(sound)
    }

    // Layout

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        boardSize = minOf(w, h) * (1 - 2 * SCREEN_MARGIN)
        boardLeft = (w - boardSize) / 2
        boardTop = (h - boardSize) / 2
        cellSize = boardSize / BOARD_CELLS
        margin = w * SCREEN_MARGIN
        panelWidth = boardLeft - margin - cellSize * 0.3f

        trackPaint.strokeWidth = cellSize * 0.08f
        outlinePaint.strokeWidth = cellSize * 0.05f
        lightLinePaint.strokeWidth = cellSize * 0.06f
        highlightPaint.strokeWidth = cellSize * 0.18f
        highlightEdgePaint.strokeWidth = cellSize * 0.25f
        if (cellSize > 0) glowPaint.shader = glow()
        titlePaint.textSize = cellSize * 0.65f
        textPaint.textSize = cellSize * 0.5f
        darkSmallTextPaint.textSize = cellSize * 0.5f
        darkTextPaint.textSize = cellSize * 0.6f

        buildPawn()

        boardBitmap = if (w > 0 && h > 0) Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888) else null
        paintBoard()
    }

    /** Redraws the empty board for the number of players and in the colors of the running game. A seat without a player is neutral. */
    private fun paintBoard() {
        paintedColors = session.gameColors
        paintedPlayerCount = session.state.playerCount
        paintedPieceCount = session.state.pieceCount
        geometry = BoardGeometry.of(session.state.board)
        fieldSize = boardSize / (2 * geometry.radius)
        trackPath.rewind()
        geometry.track.forEachIndexed { index, spot ->
            if (index == 0) trackPath.moveTo(centerX(spot), centerY(spot))
            else trackPath.lineTo(centerX(spot), centerY(spot))
        }
        trackPath.close()
        for (seat in Seat.entries) {
            val isPlaying = session.state.playerOf(seat) != null
            seatPaints[seat.ordinal] = if (isPlaying) palettePaints[session.gameColors[seat.ordinal].ordinal] else unusedPaint
        }
        val bitmap = boardBitmap ?: return
        bitmap.eraseColor(Color.TRANSPARENT)
        drawBoard(Canvas(bitmap))
    }

    /** Light around a field centered on 0,0. The field itself stays clear. */
    private fun glow(): Shader {
        val transparent = highlightColor and 0xFFFFFF
        return RadialGradient(
            0f, 0f, cellSize * GLOW_RADIUS,
            intArrayOf(transparent, transparent, highlightColor, highlightColor, transparent),
            floatArrayOf(0f, FIELD_RADIUS / GLOW_RADIUS, FIELD_RADIUS / GLOW_RADIUS, 0.68f, 1f),
            Shader.TileMode.CLAMP,
        )
    }

    private fun buildPawn() {
        val unit = cellSize
        val body = Path().apply {
            moveTo(-0.27f * unit, 0.32f * unit)
            lineTo(-0.07f * unit, -0.15f * unit)
            lineTo(0.07f * unit, -0.15f * unit)
            lineTo(0.27f * unit, 0.32f * unit)
            close()
        }
        val head = Path().apply { addCircle(0f, -0.2f * unit, 0.17f * unit, Path.Direction.CW) }
        pawnPath.op(body, head, Path.Op.UNION)
    }

    // Drawing

    override fun onDraw(canvas: Canvas) {
        val event = animation.event
        val moved = event as? GameEvent.Moved
        // Until a move is finished, the screen shows the state before it.
        val state = moved?.before ?: session.state

        boardBitmap?.let { canvas.drawBitmap(it, 0f, 0f, null) }
        if (session.menu == Menu.MAIN || session.menu == Menu.SETUP) {
            drawMenu(canvas)
            return
        }
        if (moved == null) {
            val selected = if (event == null) session.selectedMove else null
            if (selected != null) drawTarget(canvas, state, selected)
            drawPieces(canvas, state)
            if (selected != null) drawSelectedPiece(canvas, state, selected)
        } else {
            drawMove(canvas, moved)
        }
        if (geometry.isSquare) drawCornerCards(canvas, state) else drawCardColumns(canvas, state)
        if (event == null && session.isMenuOpen) drawMenu(canvas)
    }

    /** Every card is next to its seat's corner of the board. A seat without a player has none. */
    private fun drawCornerCards(canvas: Canvas, state: GameState) {
        val right = width - margin - panelWidth
        val middle = boardTop + boardSize / 2
        drawCard(canvas, state, Seat.A, margin, middle)
        drawCard(canvas, state, Seat.B, margin, boardTop)
        drawCard(canvas, state, Seat.C, right, boardTop)
        drawCard(canvas, state, Seat.D, right, middle)
    }

    /**
     * Clockwise like the seats: up on the left, then down on the right. The card of the player
     * on turn is high, so those after it in the column make room.
     */
    private fun drawCardColumns(canvas: Canvas, state: GameState) {
        val seats = state.board.seats
        val leftCount = (seats.size + 1) / 2
        val right = width - margin - panelWidth
        var bottom = boardTop + boardSize
        var top = boardTop
        for (index in seats.indices) {
            val seat = seats[index]
            val cardHeight = if (seat == state.current) boardSize / 2 else cellSize * SMALL_CARD_HEIGHT
            if (index < leftCount) {
                bottom -= cardHeight
                drawCard(canvas, state, seat, margin, bottom)
            } else {
                drawCard(canvas, state, seat, right, top)
                top += cardHeight
            }
        }
    }

    private fun drawBoard(canvas: Canvas) {
        val corner = if (geometry.isSquare) cellSize * 0.5f else boardSize / 2
        canvas.drawRoundRect(
            boardLeft, boardTop, boardLeft + boardSize, boardTop + boardSize,
            corner, corner, boardPaint,
        )
        canvas.drawPath(trackPath, trackPaint)

        for (index in geometry.track.indices) {
            drawField(canvas, geometry.track[index], fieldPaint)
        }
        val board = session.state.board
        for (seat in board.seats) {
            val paint = seatPaints[seat.ordinal]
            drawField(canvas, geometry.track[board.startField(seat)], paint)
            drawRings(canvas, geometry.home(seat), paint)
            drawRings(canvas, geometry.yard(seat), paint)
        }
    }

    /** Home and yard fields are colored rings, unlike the fully colored start field. */
    private fun drawRings(canvas: Canvas, cells: List<Spot>, paint: Paint) {
        for (index in cells.indices) {
            drawField(canvas, cells[index], paint)
            canvas.drawCircle(
                centerX(cells[index]), centerY(cells[index]), fieldSize * RING_HOLE_RADIUS, fieldPaint,
            )
        }
    }

    private fun drawField(canvas: Canvas, spot: Spot, paint: Paint) {
        canvas.drawCircle(centerX(spot), centerY(spot), fieldSize * FIELD_RADIUS, paint)
        canvas.drawCircle(centerX(spot), centerY(spot), fieldSize * FIELD_RADIUS, outlinePaint)
    }

    /** Draws all pieces except up to two that are drawn separately. */
    private fun drawPieces(canvas: Canvas, state: GameState, moving: Move? = null, captured: CapturedPiece? = null) {
        val seats = state.board.seats
        for (index in seats.indices) {
            val seat = seats[index]
            if (state.playerOf(seat) == null) continue
            val positions = state.piecesOf(seat)
            for (piece in positions.indices) {
                if (moving != null && seat == state.current && piece == moving.piece) continue
                if (captured != null && seat == captured.seat && piece == captured.piece) continue
                val spot = geometry.spotOf(seat, piece, positions[piece])
                // A light base, so that a piece does not blend with a field of its own color.
                canvas.drawCircle(centerX(spot), centerY(spot), fieldSize * PIECE_BASE_RADIUS, fieldPaint)
                drawPawn(canvas, centerX(spot), centerY(spot), fieldSize / cellSize, seatPaints[index])
            }
        }
    }

    /**
     * A glow with a faded pawn where the selected piece would land. Drawn under the pieces,
     * so an opponent that would be captured stays visible in the glow.
     */
    private fun drawTarget(canvas: Canvas, state: GameState, selected: Move) {
        val target = geometry.spotOf(state.current, selected.piece, selected.to)
        ghostPaint.color = seatPaints[state.current.ordinal].color
        ghostPaint.alpha = GHOST_ALPHA
        canvas.save()
        canvas.translate(centerX(target), centerY(target))
        canvas.scale(fieldSize / cellSize, fieldSize / cellSize)
        canvas.drawCircle(0f, 0f, cellSize * GLOW_RADIUS, glowPaint)
        canvas.drawCircle(0f, 0f, cellSize * PIECE_BASE_RADIUS, fieldPaint)
        canvas.drawPath(pawnPath, ghostPaint)
        canvas.restore()
    }

    /** The selected piece has a bright outline along its shape. */
    private fun drawSelectedPiece(canvas: Canvas, state: GameState, selected: Move) {
        val from = geometry.spotOf(state.current, selected.piece, selected.from)
        canvas.save()
        canvas.translate(centerX(from), centerY(from))
        canvas.scale(fieldSize / cellSize, fieldSize / cellSize)
        canvas.drawPath(pawnPath, highlightEdgePaint)
        canvas.drawPath(pawnPath, highlightPaint)
        canvas.restore()
        drawPawn(canvas, centerX(from), centerY(from), fieldSize / cellSize, seatPaints[state.current.ordinal])
    }

    /** The piece hops from field to field, then a captured one slides back to its yard. */
    private fun drawMove(canvas: Canvas, moved: GameEvent.Moved) {
        val seat = moved.before.current
        val move = moved.move
        val captured = moved.captured
        drawPieces(canvas, moved.before, move, captured)

        if (captured != null) {
            val from = geometry.spotOf(captured.seat, captured.piece, captured.position)
            val yard = geometry.spotOf(captured.seat, captured.piece, YARD)
            drawPawnBetween(canvas, from, yard, animation.captureProgress, 0f, seatPaints[captured.seat.ordinal])
        }

        val step = animation.landedSteps
        val isLanded = step == moved.stepCount
        val from = geometry.spotOf(seat, move.piece, if (isLanded) move.to else move.from + step)
        val to = if (isLanded) from else geometry.spotOf(seat, move.piece, move.from + step + 1)
        val progress = animation.stepProgress
        val hop = HOP_HEIGHT * 4 * progress * (1 - progress)
        drawPawnBetween(canvas, from, to, progress, hop, seatPaints[seat.ordinal])
    }

    private fun drawPawnBetween(canvas: Canvas, from: Spot, to: Spot, progress: Float, hop: Float, paint: Paint) {
        val x = centerX(from) + (centerX(to) - centerX(from)) * progress
        val y = centerY(from) + (centerY(to) - centerY(from)) * progress
        drawPawn(canvas, x, y - hop * fieldSize, fieldSize / cellSize, paint)
    }

    private fun drawPawn(canvas: Canvas, x: Float, y: Float, scale: Float, paint: Paint) {
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(scale, scale)
        canvas.drawPath(pawnPath, paint)
        canvas.drawPath(pawnPath, outlinePaint)
        canvas.restore()
    }

    /** Side card of the player on [seat], half as high as the board. */
    private fun drawCard(canvas: Canvas, state: GameState, seat: Seat, left: Float, top: Float) {
        val player = state.playerOf(seat) ?: return
        val center = left + panelWidth / 2
        val isActive = seat == state.current
        val gap = cellSize * 0.1f
        if (isActive) drawActiveBackground(canvas, left, top + gap, top + boardSize / 2 - gap)
        drawColorRow(canvas, state, seat, playerNames[player.ordinal], left, top + cellSize * 0.25f)
        if (!isActive) return

        val dieY = top + cellSize * 2.8f
        canvas.save()
        canvas.scale(CARD_DIE_SCALE, CARD_DIE_SCALE, center, dieY)
        drawCurrentDie(canvas, state, center, dieY)
        canvas.restore()
        drawPrompt(canvas, center, top + cellSize * 4.5f)
    }

    private fun drawActiveBackground(canvas: Canvas, left: Float, top: Float, bottom: Float) {
        val corner = cellSize * 0.4f
        canvas.drawRoundRect(left, top, left + panelWidth, bottom, corner, corner, panelPaint)
        canvas.drawRoundRect(left, top, left + panelWidth, bottom, corner, corner, lightLinePaint)
    }

    private fun drawCurrentDie(canvas: Canvas, state: GameState, x: Float, y: Float) {
        when (animation.event) {
            null -> drawDie(canvas, x, y, session.shownRoll)
            is GameEvent.Rolled -> drawRollingDie(canvas, x, y)
            is GameEvent.Moved -> drawDie(canvas, x, y, state.lastRoll ?: session.shownRoll)
        }
    }

    private fun drawPrompt(canvas: Canvas, x: Float, y: Float) {
        // The text would give away the result of a roll that is still being shown.
        if (animation.isRunning) return

        val prompt = session.prompt.ordinal
        canvas.drawText(promptTexts[prompt], x, y, titlePaint)
        canvas.drawText(hintTexts[prompt], x, y + cellSize * 0.8f, textPaint)
    }

    /** Pawn, label and pieces already home. */
    private fun drawColorRow(
        canvas: Canvas, state: GameState, seat: Seat, label: String, left: Float, top: Float,
    ) {
        val inset = cellSize * 0.25f
        val height = cellSize * 1.5f
        val paint = seatPaints[seat.ordinal]
        val pawnX = left + cellSize * 0.9f
        canvas.drawCircle(pawnX, top + height / 2, cellSize * 0.5f, fieldPaint)
        drawPawn(canvas, pawnX, top + height / 2, 1.1f, paint)

        val contentCenter = (pawnX + cellSize * 0.5f + left + panelWidth - inset) / 2
        drawFitted(canvas, label, contentCenter, top + cellSize * 0.65f, left + panelWidth - inset - pawnX - cellSize * 0.8f, textPaint)

        val positions = state.piecesOf(seat)
        var home = 0
        for (piece in positions.indices) if (positions[piece] >= state.board.firstHome) home++
        val gap = cellSize * 0.45f
        val dotRadius = cellSize * 0.14f
        for (dot in positions.indices) {
            val x = contentCenter + (dot - (positions.size - 1) / 2f) * gap
            if (dot < home) canvas.drawCircle(x, top + cellSize * 1.1f, dotRadius, fieldPaint)
            canvas.drawCircle(x, top + cellSize * 1.1f, dotRadius, lightLinePaint)
        }
    }

    /** Text squeezed to [maxWidth] when it is longer. Keeps its height, so it stays readable. */
    private fun drawFitted(canvas: Canvas, text: String, x: Float, y: Float, maxWidth: Float, paint: Paint) {
        val textWidth = paint.measureText(text)
        if (textWidth > maxWidth) paint.textScaleX = maxWidth / textWidth
        canvas.drawText(text, x, y, paint)
        paint.textScaleX = 1f
    }

    private fun drawRollingDie(canvas: Canvas, x: Float, y: Float) {
        val left = 1 - animation.rollProgress
        canvas.save()
        canvas.rotate(ROLL_ANGLE * left, x, y)
        canvas.scale(1 - 0.2f * left, 1 - 0.2f * left, x, y)
        drawDie(canvas, x, y, ROLLING_FACES[animation.rollFrame % ROLLING_FACES.size])
        canvas.restore()
    }

    private fun drawDie(canvas: Canvas, x: Float, y: Float, value: Int) {
        val half = cellSize * 1.1f
        val corner = cellSize * 0.35f
        canvas.drawRoundRect(x - half, y - half, x + half, y + half, corner, corner, fieldPaint)
        canvas.drawRoundRect(x - half, y - half, x + half, y + half, corner, corner, outlinePaint)

        val offset = cellSize * 0.6f
        if (value % 2 == 1) drawPip(canvas, x, y)
        if (value >= 2) {
            drawPip(canvas, x - offset, y - offset)
            drawPip(canvas, x + offset, y + offset)
        }
        if (value >= 4) {
            drawPip(canvas, x + offset, y - offset)
            drawPip(canvas, x - offset, y + offset)
        }
        if (value == 6) {
            drawPip(canvas, x - offset, y)
            drawPip(canvas, x + offset, y)
        }
    }

    private fun drawPip(canvas: Canvas, x: Float, y: Float) {
        canvas.drawCircle(x, y, cellSize * 0.2f, inkPaint)
    }

    private fun drawMenu(canvas: Canvas) {
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), dimPaint)

        val items = session.menuItems
        val center = width / 2f
        val halfWidth = cellSize * if (session.menu == Menu.SETUP) 4.2f else 2.8f
        // Many players need lower rows to fit between the title and the hint.
        val step = minOf(cellSize * 1.6f, (boardSize - cellSize * 1.7f) / items.size)
        val itemHeight = step * 0.75f
        var top = (height - items.size * step) / 2 + cellSize * 0.4f

        val winner = session.winner
        val title = when {
            session.menu == Menu.SETUP -> newGameText
            session.menu == Menu.END && winner != null -> winTexts[winner.ordinal]
            else -> appName
        }
        canvas.drawText(title, center, top - cellSize * 0.7f, titlePaint)

        for (index in items.indices) {
            val isSelected = index == session.selectedMenuIndex
            val corner = itemHeight / 2
            val background = if (isSelected) fieldPaint else panelPaint
            // The selected item is also wider, so it does not stand out by color alone.
            val half = if (isSelected) halfWidth * 1.15f else halfWidth
            canvas.drawRoundRect(center - half, top, center + half, top + itemHeight, corner, corner, background)
            val item = items[index]
            val baseline = top + itemHeight / 2 + cellSize * 0.21f
            val seat = item.seat
            if (seat == null) {
                canvas.drawText(menuText(item), center, baseline, if (isSelected) darkTextPaint else textPaint)
            } else {
                drawColorItem(canvas, seat, center, top + itemHeight / 2, itemHeight, isSelected)
            }
            if (isSelected && (seat != null || item == MenuItem.PLAYERS || item == MenuItem.PIECES || item == MenuItem.SOUND || item == MenuItem.PHONE)) {
                canvas.drawText("◀", center - half + cellSize * 0.6f, baseline, darkTextPaint)
                canvas.drawText("▶", center + half - cellSize * 0.6f, baseline, darkTextPaint)
            }
            top += step
        }
        if (session.selectedMenuItem?.seat != null) {
            canvas.drawText(setupHintText, center, top + cellSize * 0.3f, textPaint)
        }
        if (session.isPhoneOn) drawPhoneAddress(canvas, center - halfWidth * 1.15f)
    }

    /** QR code and address, between the left margin and the menu. */
    private fun drawPhoneAddress(canvas: Canvas, menuLeft: Float) {
        val center = (margin + menuLeft) / 2
        val middle = height / 2f
        val half = (menuLeft - margin) / 2 - cellSize * 0.1f
        val corner = cellSize * 0.4f
        val code = qrCode
        val address = phoneAddress
        if (code == null || address == null) {
            canvas.drawRoundRect(center - half, middle - cellSize, center + half, middle + cellSize, corner, corner, panelPaint)
            canvas.drawText(noNetworkText, center, middle + cellSize * 0.18f, textPaint)
            return
        }
        // Whole pixels, so that no thin lines show between the squares.
        val square = floor(minOf(half * 2 - cellSize * 0.4f, cellSize * 5.6f) / (QrCode.SIZE + 2 * QR_BORDER))
        val size = square * (QrCode.SIZE + 2 * QR_BORDER)
        val left = floor(center - size / 2)
        val top = floor(middle - size / 2)
        canvas.drawRoundRect(
            center - half, top - cellSize * 1.1f, center + half, top + size + cellSize * 1.2f, corner, corner, panelPaint,
        )
        canvas.drawText(phoneHintText, center, top - cellSize * 0.35f, textPaint)
        canvas.drawRect(left, top, left + size, top + size, fieldPaint)
        for (y in 0 until QrCode.SIZE) for (x in 0 until QrCode.SIZE) {
            if (!code.isDark(x, y)) continue
            val squareLeft = left + (x + QR_BORDER) * square
            val squareTop = top + (y + QR_BORDER) * square
            canvas.drawRect(squareLeft, squareTop, squareLeft + square, squareTop + square, qrPaint)
        }
        canvas.drawText(address, center, top + size + cellSize * 0.8f, textPaint)
    }

    /** Player, piece and name of the color, so that the choice does not depend on seeing colors. */
    private fun drawColorItem(canvas: Canvas, seat: Seat, center: Float, y: Float, itemHeight: Float, isSelected: Boolean) {
        val player = playerOf(seat, session.playerCount) ?: return
        val color = session.chosenColors[seat.ordinal].ordinal
        val paint = if (isSelected) darkSmallTextPaint else textPaint
        val baseline = y + cellSize * 0.18f
        drawFitted(canvas, playerNames[player.ordinal], center - cellSize * 2.1f, baseline, cellSize * 3f, paint)
        canvas.drawCircle(center, y, itemHeight * 0.42f, fieldPaint)
        drawPawn(canvas, center, y, itemHeight / cellSize * 0.92f, palettePaints[color])
        canvas.drawText(paletteNames[color], center + cellSize * 2.1f, baseline, paint)
    }

    private fun menuText(item: MenuItem): String = when (item) {
        MenuItem.CONTINUE -> continueText
        MenuItem.NEW_GAME -> newGameText
        MenuItem.COLOR_A, MenuItem.COLOR_B, MenuItem.COLOR_C, MenuItem.COLOR_D,
        MenuItem.COLOR_E, MenuItem.COLOR_F -> "" // Drawn by drawColorItem.
        MenuItem.PLAYERS -> playersTexts[session.playerCount - PLAYER_COUNTS.first]
        MenuItem.PIECES -> piecesTexts[session.pieceCount - PIECE_COUNTS.first]
        MenuItem.PLAY -> playText
        MenuItem.SOUND -> if (session.isSoundOn) soundOnText else soundOffText
        MenuItem.PHONE -> if (session.isPhoneOn) phoneOnText else phoneOffText
        MenuItem.MAIN_MENU -> mainMenuText
        MenuItem.QUIT -> quitText
    }

    private fun centerX(spot: Spot) = boardLeft + boardSize / 2 + spot.x * fieldSize

    private fun centerY(spot: Spot) = boardTop + boardSize / 2 + spot.y * fieldSize

    private companion object {
        const val SCREEN_MARGIN = 0.05f

        const val AWAKE_TIME_IN_GAME = 30 * 60_000L
        const val AWAKE_TIME_IN_MENU = 60_000L

        /** Height of the board in cells of the screen layout. */
        const val BOARD_CELLS = 11.5f
        const val SMALL_CARD_HEIGHT = 1.75f

        // In fields.
        const val FIELD_RADIUS = 0.4f
        const val RING_HOLE_RADIUS = 0.24f
        const val PIECE_BASE_RADIUS = 0.33f
        const val GLOW_RADIUS = 0.72f
        const val GHOST_ALPHA = 130

        /** Light border that scanners need, in squares of the QR code. */
        const val QR_BORDER = 4

        const val HOP_HEIGHT = 0.35f

        const val CARD_DIE_SCALE = 0.8f
        const val ROLL_ANGLE = 270f
        val ROLLING_FACES = intArrayOf(3, 5, 1, 6, 2, 4)

        val PieceColor.colorRes: Int
            get() = when (this) {
                PieceColor.RED -> R.color.piece_red
                PieceColor.ORANGE -> R.color.piece_orange
                PieceColor.YELLOW -> R.color.piece_yellow
                PieceColor.GREEN -> R.color.piece_green
                PieceColor.TEAL -> R.color.piece_teal
                PieceColor.BLUE -> R.color.piece_blue
                PieceColor.PURPLE -> R.color.piece_purple
                PieceColor.PINK -> R.color.piece_pink
                PieceColor.BLACK -> R.color.piece_black
            }

        val PieceColor.nameRes: Int
            get() = when (this) {
                PieceColor.RED -> R.string.red
                PieceColor.ORANGE -> R.string.orange
                PieceColor.YELLOW -> R.string.yellow
                PieceColor.GREEN -> R.string.green
                PieceColor.TEAL -> R.string.teal
                PieceColor.BLUE -> R.string.blue
                PieceColor.PURPLE -> R.string.purple
                PieceColor.PINK -> R.string.pink
                PieceColor.BLACK -> R.string.black
            }

        val Prompt.textRes: Int
            get() = when (this) {
                Prompt.ROLL -> R.string.prompt_roll
                Prompt.ROLL_AGAIN -> R.string.prompt_roll_again
                Prompt.TRY_AGAIN -> R.string.prompt_try_again
                Prompt.CHOOSE_PIECE -> R.string.prompt_choose_piece
                Prompt.NO_MOVE -> R.string.prompt_no_move
            }

        val Prompt.hintRes: Int
            get() = when (this) {
                Prompt.ROLL, Prompt.ROLL_AGAIN, Prompt.TRY_AGAIN -> R.string.hint_roll
                Prompt.CHOOSE_PIECE -> R.string.hint_choose_piece
                Prompt.NO_MOVE -> R.string.hint_no_move
            }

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
