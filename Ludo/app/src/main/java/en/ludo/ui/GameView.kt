package en.ludo.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import en.ludo.R
import en.ludo.rules.FIRST_HOME
import en.ludo.rules.GameState
import en.ludo.rules.Move
import en.ludo.rules.PIECES_PER_SEAT
import en.ludo.rules.PLAYER_COUNTS
import en.ludo.rules.Player
import en.ludo.rules.Seat
import en.ludo.rules.YARD
import en.ludo.rules.playerOf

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
) : View(context) {

    private val animation = GameAnimation(::playSound)
    private val animationTick = Runnable(::tick)

    private val boardPaint = fillPaint(context.getColor(R.color.board))
    private val fieldPaint = fillPaint(context.getColor(R.color.field))
    private val panelPaint = fillPaint(context.getColor(R.color.panel))
    private val dimPaint = fillPaint(context.getColor(R.color.dim))
    private val inkPaint = fillPaint(context.getColor(R.color.line))
    private val palettePaints = PieceColor.entries.map { fillPaint(context.getColor(it.colorRes)) }

    private val unusedPaint = fillPaint(context.getColor(R.color.unused))

    /** Paints of the running game, by seat. */
    private val seatPaints = Array(SEATS.size) { unusedPaint }

    private val trackPaint = strokePaint(context.getColor(R.color.line))
    private val outlinePaint = strokePaint(context.getColor(R.color.line))
    private val selectionPaint = strokePaint(context.getColor(R.color.line))
    private val lightLinePaint = strokePaint(context.getColor(R.color.field))

    private val titlePaint = textPaint(context.getColor(R.color.field), bold = true)
    private val textPaint = textPaint(context.getColor(R.color.field), bold = false)
    private val darkSmallTextPaint = textPaint(context.getColor(R.color.line), bold = true)
    private val darkTextPaint = textPaint(context.getColor(R.color.line), bold = true)

    private val playerNames = listOf(
        R.string.player_1, R.string.player_2, R.string.player_3, R.string.player_4,
    ).map(context::getString)
    private val winTexts = listOf(
        R.string.player_1_wins, R.string.player_2_wins, R.string.player_3_wins, R.string.player_4_wins,
    ).map(context::getString)
    private val paletteNames = PieceColor.entries.map { context.getString(it.nameRes) }
    private val promptTexts = Prompt.entries.map { context.getString(it.textRes) }
    private val hintTexts = Prompt.entries.map { context.getString(it.hintRes) }
    private val newGameText = context.getString(R.string.menu_new_game)
    private val playText = context.getString(R.string.menu_play)
    private val continueText = context.getString(R.string.menu_continue)
    private val mainMenuText = context.getString(R.string.menu_main)
    private val quitText = context.getString(R.string.menu_quit)
    private val playersTexts = PLAYER_COUNTS.map { context.getString(R.string.menu_players, it) }
    private val soundOnText = context.getString(R.string.menu_sound_on)
    private val soundOffText = context.getString(R.string.menu_sound_off)
    private val appName = context.getString(R.string.app_name)

    /** The empty board, drawn once so that animations stay cheap on a weak GPU. */
    private var boardBitmap: Bitmap? = null
    private val trackPath = Path()
    /** A pawn centered on 0,0 for a cell of the current size. */
    private val pawnPath = Path()

    private var boardLeft = 0f
    private var boardTop = 0f
    private var boardSize = 0f
    private var cellSize = 0f
    private var margin = 0f
    private var panelWidth = 0f

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        defaultFocusHighlightEnabled = false
    }

    // Input

    fun back() {
        // While the winning move is still shown, only skip to the win screen.
        val skipsToWinScreen = animation.isRunning && session.menu == Menu.END
        animation.finish()
        if (!skipsToWinScreen) session.back()
        invalidate()
    }

    fun showMainMenu() {
        animation.finish()
        session.showMainMenu()
        invalidate()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (animation.isRunning && isGameKey(keyCode)) {
            // The press only skips the animation, so that nobody confirms what they have not seen.
            if (event.repeatCount == 0) animation.finish()
            invalidate()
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
        invalidate()
        return true
    }

    private fun isGameKey(keyCode: Int): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
        KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> true
        else -> false
    }

    private fun pressOk() {
        val isNewGame = session.selectedMenuItem == MenuItem.PLAY
        val event = session.ok()
        if (isNewGame) paintBoard()
        if (event == null) return
        animation.start(event, SystemClock.uptimeMillis())
        if (ValueAnimator.areAnimatorsEnabled()) postOnAnimation(animationTick) else animation.finish()
    }

    private fun tick() {
        if (!animation.isRunning) return
        animation.update(SystemClock.uptimeMillis())
        invalidate()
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
        cellSize = boardSize / (BoardGeometry.GRID_SIZE + 2 * BOARD_PADDING)
        margin = w * SCREEN_MARGIN
        panelWidth = boardLeft - margin - cellSize * 0.3f

        trackPaint.strokeWidth = cellSize * 0.08f
        outlinePaint.strokeWidth = cellSize * 0.05f
        selectionPaint.strokeWidth = cellSize * 0.13f
        lightLinePaint.strokeWidth = cellSize * 0.06f
        titlePaint.textSize = cellSize * 0.65f
        textPaint.textSize = cellSize * 0.5f
        darkSmallTextPaint.textSize = cellSize * 0.5f
        darkTextPaint.textSize = cellSize * 0.6f

        trackPath.rewind()
        BoardGeometry.track.forEachIndexed { index, cell ->
            if (index == 0) trackPath.moveTo(centerX(cell), centerY(cell))
            else trackPath.lineTo(centerX(cell), centerY(cell))
        }
        trackPath.close()
        buildPawn()

        boardBitmap = if (w > 0 && h > 0) Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888) else null
        paintBoard()
    }

    /** Redraws the empty board in the colors of the running game. A seat without a player is neutral. */
    private fun paintBoard() {
        for (seat in SEATS) {
            val isPlaying = session.state.playerOf(seat) != null
            seatPaints[seat.ordinal] = if (isPlaying) palettePaints[session.gameColors[seat.ordinal].ordinal] else unusedPaint
        }
        val bitmap = boardBitmap ?: return
        bitmap.eraseColor(Color.TRANSPARENT)
        drawBoard(Canvas(bitmap))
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
            drawPieces(canvas, state)
            if (event == null) drawSelection(canvas, state)
        } else {
            drawMove(canvas, moved)
        }
        val rightPanel = width - margin - panelWidth
        if (state.playerCount == 2) {
            drawPanel(canvas, state, Player.ONE, margin)
            drawPanel(canvas, state, Player.TWO, rightPanel)
        } else {
            // Every card is next to its seat's corner of the board. A seat without a player has none.
            val middle = boardTop + boardSize / 2
            drawCard(canvas, state, Seat.A, margin, middle)
            drawCard(canvas, state, Seat.B, margin, boardTop)
            drawCard(canvas, state, Seat.C, rightPanel, boardTop)
            drawCard(canvas, state, Seat.D, rightPanel, middle)
        }
        if (event == null && session.isMenuOpen) drawMenu(canvas)
    }

    private fun drawBoard(canvas: Canvas) {
        val corner = cellSize * 0.5f
        canvas.drawRoundRect(
            boardLeft, boardTop, boardLeft + boardSize, boardTop + boardSize,
            corner, corner, boardPaint,
        )
        canvas.drawPath(trackPath, trackPaint)

        for (index in BoardGeometry.track.indices) {
            drawField(canvas, BoardGeometry.track[index], fieldPaint)
        }
        for (index in SEATS.indices) {
            val seat = SEATS[index]
            val paint = seatPaints[index]
            drawField(canvas, BoardGeometry.track[seat.startField], paint)
            drawRings(canvas, BoardGeometry.home(seat), paint)
            drawRings(canvas, BoardGeometry.yard(seat), paint)
        }
    }

    /** Home and yard fields are colored rings, unlike the fully colored start field. */
    private fun drawRings(canvas: Canvas, cells: List<Cell>, paint: Paint) {
        for (index in cells.indices) {
            drawField(canvas, cells[index], paint)
            canvas.drawCircle(
                centerX(cells[index]), centerY(cells[index]), cellSize * RING_HOLE_RADIUS, fieldPaint,
            )
        }
    }

    private fun drawField(canvas: Canvas, cell: Cell, paint: Paint) {
        canvas.drawCircle(centerX(cell), centerY(cell), cellSize * FIELD_RADIUS, paint)
        canvas.drawCircle(centerX(cell), centerY(cell), cellSize * FIELD_RADIUS, outlinePaint)
    }

    /** Draws all pieces except up to two that are drawn separately. */
    private fun drawPieces(canvas: Canvas, state: GameState, moving: Move? = null, captured: CapturedPiece? = null) {
        for (index in SEATS.indices) {
            val seat = SEATS[index]
            if (state.playerOf(seat) == null) continue
            val positions = state.piecesOf(seat)
            for (piece in positions.indices) {
                if (moving != null && seat == state.current && piece == moving.piece) continue
                if (captured != null && seat == captured.seat && piece == captured.piece) continue
                val cell = BoardGeometry.cellOf(seat, piece, positions[piece])
                // A light base, so that a piece does not blend with a field of its own color.
                canvas.drawCircle(centerX(cell), centerY(cell), cellSize * PIECE_BASE_RADIUS, fieldPaint)
                drawPawn(canvas, centerX(cell), centerY(cell), 1f, seatPaints[index])
            }
        }
    }

    private fun drawSelection(canvas: Canvas, state: GameState) {
        val selected = session.selectedMove ?: return

        // The target gets a ring, the selected piece a filled disc and a bigger pawn.
        val target = BoardGeometry.cellOf(state.current, selected.piece, selected.to)
        canvas.drawCircle(centerX(target), centerY(target), cellSize * SELECTION_RADIUS, selectionPaint)

        val from = BoardGeometry.cellOf(state.current, selected.piece, selected.from)
        canvas.drawCircle(centerX(from), centerY(from), cellSize * SELECTED_DISC_RADIUS, inkPaint)
        canvas.drawCircle(centerX(from), centerY(from), cellSize * SELECTION_RADIUS, fieldPaint)
        drawPawn(canvas, centerX(from), centerY(from), SELECTED_SCALE, seatPaints[state.current.ordinal])
    }

    /** The piece hops from field to field, then a captured one slides back to its yard. */
    private fun drawMove(canvas: Canvas, moved: GameEvent.Moved) {
        val seat = moved.before.current
        val move = moved.move
        val captured = moved.captured
        drawPieces(canvas, moved.before, move, captured)

        if (captured != null) {
            val from = BoardGeometry.cellOf(captured.seat, captured.piece, captured.position)
            val yard = BoardGeometry.cellOf(captured.seat, captured.piece, YARD)
            drawPawnBetween(canvas, from, yard, animation.captureProgress, 0f, seatPaints[captured.seat.ordinal])
        }

        val step = animation.landedSteps
        val isLanded = step == moved.stepCount
        val from = BoardGeometry.cellOf(seat, move.piece, if (isLanded) move.to else move.from + step)
        val to = if (isLanded) from else BoardGeometry.cellOf(seat, move.piece, move.from + step + 1)
        val progress = animation.stepProgress
        val hop = HOP_HEIGHT * 4 * progress * (1 - progress)
        drawPawnBetween(canvas, from, to, progress, hop, seatPaints[seat.ordinal])
    }

    private fun drawPawnBetween(canvas: Canvas, from: Cell, to: Cell, progress: Float, hop: Float, paint: Paint) {
        val x = centerX(from) + (centerX(to) - centerX(from)) * progress
        val y = centerY(from) + (centerY(to) - centerY(from)) * progress
        drawPawn(canvas, x, y - hop * cellSize, SELECTED_SCALE, paint)
    }

    private fun drawPawn(canvas: Canvas, x: Float, y: Float, scale: Float, paint: Paint) {
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(scale, scale)
        canvas.drawPath(pawnPath, paint)
        canvas.drawPath(pawnPath, outlinePaint)
        canvas.restore()
    }

    /** Side panel of a player with two seats, over the whole height of the board. */
    private fun drawPanel(canvas: Canvas, state: GameState, player: Player, left: Float) {
        val isActive = state.playerOf(state.current) == player
        val center = left + panelWidth / 2
        if (isActive) drawActiveBackground(canvas, left, boardTop, boardTop + boardSize)
        canvas.drawText(playerNames[player.ordinal], center, boardTop + cellSize * 1.1f, titlePaint)

        var top = boardTop + cellSize * 1.7f
        for (index in SEATS.indices) {
            if (state.playerOf(SEATS[index]) != player) continue
            drawColorRow(canvas, state, SEATS[index], paletteNames[session.gameColors[index].ordinal], left, top)
            if (SEATS[index] == state.current) drawRowFrame(canvas, left, top)
            top += cellSize * 1.7f
        }
        if (!isActive) return

        drawCurrentDie(canvas, state, center, boardTop + cellSize * 6.9f)
        drawPrompt(canvas, center, boardTop + cellSize * 9.2f)
    }

    /** Side card of a player with one seat, half as high as the panel. */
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
            is GameEvent.Moved -> drawDie(canvas, x, y, state.lastRoll)
        }
    }

    private fun drawPrompt(canvas: Canvas, x: Float, y: Float) {
        // The text would give away the result of a roll that is still being shown.
        if (animation.isRunning) return

        val prompt = session.prompt.ordinal
        canvas.drawText(promptTexts[prompt], x, y, titlePaint)
        canvas.drawText(hintTexts[prompt], x, y + cellSize * 0.8f, textPaint)
    }

    /** Marks which of the player's two seats is on turn. */
    private fun drawRowFrame(canvas: Canvas, left: Float, top: Float) {
        val inset = cellSize * 0.25f
        val corner = cellSize * 0.25f
        canvas.drawRoundRect(
            left + inset, top, left + panelWidth - inset, top + cellSize * 1.5f, corner, corner, lightLinePaint,
        )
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
        canvas.drawText(label, contentCenter, top + cellSize * 0.65f, textPaint)

        val positions = state.piecesOf(seat)
        var home = 0
        for (piece in positions.indices) if (positions[piece] >= FIRST_HOME) home++
        val gap = cellSize * 0.45f
        val dotRadius = cellSize * 0.14f
        for (dot in 0 until PIECES_PER_SEAT) {
            val x = contentCenter + (dot - (PIECES_PER_SEAT - 1) / 2f) * gap
            if (dot < home) canvas.drawCircle(x, top + cellSize * 1.1f, dotRadius, fieldPaint)
            canvas.drawCircle(x, top + cellSize * 1.1f, dotRadius, lightLinePaint)
        }
    }

    private fun drawRollingDie(canvas: Canvas, x: Float, y: Float) {
        val left = 1 - animation.rollProgress
        canvas.save()
        canvas.rotate(ROLL_ANGLE * left, x, y)
        canvas.scale(1 - 0.2f * left, 1 - 0.2f * left, x, y)
        drawDie(canvas, x, y, ROLLING_FACES[animation.rollFrame % ROLLING_FACES.size])
        canvas.restore()
    }

    /** The die is blank until it is rolled. */
    private fun drawDie(canvas: Canvas, x: Float, y: Float, value: Int?) {
        val half = cellSize * 1.1f
        val corner = cellSize * 0.35f
        canvas.drawRoundRect(x - half, y - half, x + half, y + half, corner, corner, fieldPaint)
        canvas.drawRoundRect(x - half, y - half, x + half, y + half, corner, corner, outlinePaint)

        if (value == null) return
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
        val itemHeight = cellSize * 1.2f
        val step = cellSize * 1.6f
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
            val baseline = top + itemHeight * 0.68f
            val seat = item.seat
            if (seat == null) {
                canvas.drawText(menuText(item), center, baseline, if (isSelected) darkTextPaint else textPaint)
            } else {
                drawColorItem(canvas, seat, center, top + itemHeight / 2, isSelected)
            }
            if (isSelected && (seat != null || item == MenuItem.PLAYERS || item == MenuItem.SOUND)) {
                canvas.drawText("◀", center - half + cellSize * 0.6f, baseline, darkTextPaint)
                canvas.drawText("▶", center + half - cellSize * 0.6f, baseline, darkTextPaint)
            }
            top += step
        }
    }

    /** Player, piece and name of the color, so that the choice does not depend on seeing colors. */
    private fun drawColorItem(canvas: Canvas, seat: Seat, center: Float, y: Float, isSelected: Boolean) {
        val player = playerOf(seat, session.playerCount) ?: return
        val color = session.chosenColors[seat.ordinal].ordinal
        val paint = if (isSelected) darkSmallTextPaint else textPaint
        val baseline = y + cellSize * 0.18f
        canvas.drawText(playerNames[player.ordinal], center - cellSize * 2.1f, baseline, paint)
        canvas.drawCircle(center, y, cellSize * 0.5f, fieldPaint)
        drawPawn(canvas, center, y, 1.1f, palettePaints[color])
        canvas.drawText(paletteNames[color], center + cellSize * 2.1f, baseline, paint)
    }

    private fun menuText(item: MenuItem): String = when (item) {
        MenuItem.CONTINUE -> continueText
        MenuItem.NEW_GAME -> newGameText
        MenuItem.COLOR_A, MenuItem.COLOR_B, MenuItem.COLOR_C, MenuItem.COLOR_D -> "" // Drawn by drawColorItem.
        MenuItem.PLAYERS -> playersTexts[session.playerCount - PLAYER_COUNTS.first]
        MenuItem.PLAY -> playText
        MenuItem.SOUND -> if (session.isSoundOn) soundOnText else soundOffText
        MenuItem.MAIN_MENU -> mainMenuText
        MenuItem.QUIT -> quitText
    }

    private fun centerX(cell: Cell) = boardLeft + (BOARD_PADDING + cell.column + 0.5f) * cellSize

    private fun centerY(cell: Cell) = boardTop + (BOARD_PADDING + cell.row + 0.5f) * cellSize

    private companion object {
        const val SCREEN_MARGIN = 0.05f

        // In cells.
        const val BOARD_PADDING = 0.25f
        const val FIELD_RADIUS = 0.4f
        const val RING_HOLE_RADIUS = 0.24f
        const val PIECE_BASE_RADIUS = 0.33f
        const val SELECTION_RADIUS = 0.46f
        const val SELECTED_DISC_RADIUS = 0.6f

        const val HOP_HEIGHT = 0.35f

        const val SELECTED_SCALE = 1.25f
        const val CARD_DIE_SCALE = 0.8f
        const val ROLL_ANGLE = 270f
        val ROLLING_FACES = intArrayOf(3, 5, 1, 6, 2, 4)

        val SEATS = Seat.entries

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
