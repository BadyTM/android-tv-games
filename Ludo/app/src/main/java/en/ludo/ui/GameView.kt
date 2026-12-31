package en.ludo.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.view.KeyEvent
import android.view.View
import en.ludo.R
import en.ludo.rules.FIRST_HOME
import en.ludo.rules.PIECES_PER_COLOR
import en.ludo.rules.Player
import en.ludo.rules.PlayerColor

/**
 * Draws the game and passes remote control buttons to [session].
 * The background around the board is the window background.
 *
 * Loops in drawing code use indexes, because iterators would allocate on every frame.
 */
@SuppressLint("ViewConstructor") // Never inflated from XML.
class GameView(context: Context, private val session: GameSession) : View(context) {

    private val boardPaint = fillPaint(context.getColor(R.color.board))
    private val fieldPaint = fillPaint(context.getColor(R.color.field))
    private val panelPaint = fillPaint(context.getColor(R.color.panel))
    private val dimPaint = fillPaint(context.getColor(R.color.dim))
    private val inkPaint = fillPaint(context.getColor(R.color.line))
    private val colorPaints = COLORS.map { fillPaint(context.getColor(it.colorRes)) }

    private val trackPaint = strokePaint(context.getColor(R.color.line))
    private val outlinePaint = strokePaint(context.getColor(R.color.line))
    private val selectionPaint = strokePaint(context.getColor(R.color.line))
    private val lightLinePaint = strokePaint(context.getColor(R.color.field))

    private val titlePaint = textPaint(context.getColor(R.color.field), bold = true)
    private val textPaint = textPaint(context.getColor(R.color.field), bold = false)
    private val darkTextPaint = textPaint(context.getColor(R.color.line), bold = true)

    private val playerNames = listOf(context.getString(R.string.player_1), context.getString(R.string.player_2))
    private val winTexts = listOf(context.getString(R.string.player_1_wins), context.getString(R.string.player_2_wins))
    private val colorNames = COLORS.map { context.getString(it.nameRes) }
    private val promptTexts = Prompt.entries.map { context.getString(it.textRes) }
    private val hintTexts = Prompt.entries.map { context.getString(it.hintRes) }
    private val menuTexts = MenuItem.entries.map { context.getString(it.textRes) }
    private val pausedText = context.getString(R.string.paused)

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
        session.back()
        invalidate()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER ->
                // A held button must not play several turns.
                if (event.repeatCount == 0) session.ok()
            KeyEvent.KEYCODE_DPAD_LEFT -> session.previousPiece()
            KeyEvent.KEYCODE_DPAD_RIGHT -> session.nextPiece()
            KeyEvent.KEYCODE_DPAD_UP -> session.menuUp()
            KeyEvent.KEYCODE_DPAD_DOWN -> session.menuDown()
            else -> return super.onKeyDown(keyCode, event)
        }
        invalidate()
        return true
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
        darkTextPaint.textSize = cellSize * 0.6f

        trackPath.rewind()
        BoardGeometry.track.forEachIndexed { index, cell ->
            if (index == 0) trackPath.moveTo(centerX(cell), centerY(cell))
            else trackPath.lineTo(centerX(cell), centerY(cell))
        }
        trackPath.close()
        buildPawn()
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
        drawBoard(canvas)
        drawPieces(canvas)
        drawPanel(canvas, Player.ONE, margin)
        drawPanel(canvas, Player.TWO, width - margin - panelWidth)
        if (session.isMenuOpen) drawMenu(canvas)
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
        for (index in COLORS.indices) {
            val color = COLORS[index]
            val paint = colorPaints[index]
            drawField(canvas, BoardGeometry.track[color.startField], paint)
            drawRings(canvas, BoardGeometry.home(color), paint)
            drawRings(canvas, BoardGeometry.yard(color), paint)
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

    private fun drawPieces(canvas: Canvas) {
        val state = session.state
        val selected = session.selectedMove
        for (index in COLORS.indices) {
            val color = COLORS[index]
            val positions = state.piecesOf(color)
            for (piece in positions.indices) {
                if (selected != null && color == state.current && piece == selected.piece) continue
                val cell = BoardGeometry.cellOf(color, piece, positions[piece])
                // A light base, so that a piece does not blend with a field of its own color.
                canvas.drawCircle(centerX(cell), centerY(cell), cellSize * PIECE_BASE_RADIUS, fieldPaint)
                drawPawn(canvas, centerX(cell), centerY(cell), 1f, colorPaints[index])
            }
        }
        if (selected == null) return

        // The target gets a ring, the selected piece a filled disc and a bigger pawn.
        val target = BoardGeometry.cellOf(state.current, selected.piece, selected.to)
        canvas.drawCircle(centerX(target), centerY(target), cellSize * SELECTION_RADIUS, selectionPaint)

        val from = BoardGeometry.cellOf(state.current, selected.piece, selected.from)
        canvas.drawCircle(centerX(from), centerY(from), cellSize * SELECTED_DISC_RADIUS, inkPaint)
        canvas.drawCircle(centerX(from), centerY(from), cellSize * SELECTION_RADIUS, fieldPaint)
        drawPawn(canvas, centerX(from), centerY(from), SELECTED_SCALE, colorPaints[state.current.ordinal])
    }

    private fun drawPawn(canvas: Canvas, x: Float, y: Float, scale: Float, paint: Paint) {
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(scale, scale)
        canvas.drawPath(pawnPath, paint)
        canvas.drawPath(pawnPath, outlinePaint)
        canvas.restore()
    }

    private fun drawPanel(canvas: Canvas, player: Player, left: Float) {
        val isActive = session.state.current.player == player
        val center = left + panelWidth / 2
        if (isActive) {
            val corner = cellSize * 0.4f
            canvas.drawRoundRect(left, boardTop, left + panelWidth, boardTop + boardSize, corner, corner, panelPaint)
            canvas.drawRoundRect(left, boardTop, left + panelWidth, boardTop + boardSize, corner, corner, lightLinePaint)
        }
        canvas.drawText(playerNames[player.ordinal], center, boardTop + cellSize * 1.1f, titlePaint)

        var top = boardTop + cellSize * 1.7f
        for (index in COLORS.indices) {
            if (COLORS[index].player != player) continue
            drawColorRow(canvas, COLORS[index], left, top)
            top += cellSize * 1.7f
        }
        if (!isActive) return

        val prompt = session.prompt.ordinal
        drawDie(canvas, center, boardTop + cellSize * 6.9f)
        canvas.drawText(promptTexts[prompt], center, boardTop + cellSize * 9.2f, titlePaint)
        canvas.drawText(hintTexts[prompt], center, boardTop + cellSize * 10.1f, textPaint)
    }

    /** Pawn, name and pieces already home. The color on turn is framed. */
    private fun drawColorRow(canvas: Canvas, color: PlayerColor, left: Float, top: Float) {
        val inset = cellSize * 0.25f
        val height = cellSize * 1.5f
        val paint = colorPaints[color.ordinal]
        if (color == session.state.current) {
            val corner = cellSize * 0.25f
            canvas.drawRoundRect(
                left + inset, top, left + panelWidth - inset, top + height, corner, corner, lightLinePaint,
            )
        }
        val pawnX = left + cellSize * 0.9f
        canvas.drawCircle(pawnX, top + height / 2, cellSize * 0.5f, fieldPaint)
        drawPawn(canvas, pawnX, top + height / 2, 1.1f, paint)

        val contentCenter = (pawnX + cellSize * 0.5f + left + panelWidth - inset) / 2
        canvas.drawText(colorNames[color.ordinal], contentCenter, top + cellSize * 0.65f, textPaint)

        val positions = session.state.piecesOf(color)
        var home = 0
        for (piece in positions.indices) if (positions[piece] >= FIRST_HOME) home++
        val gap = cellSize * 0.45f
        val dotRadius = cellSize * 0.14f
        for (dot in 0 until PIECES_PER_COLOR) {
            val x = contentCenter + (dot - (PIECES_PER_COLOR - 1) / 2f) * gap
            if (dot < home) canvas.drawCircle(x, top + cellSize * 1.1f, dotRadius, fieldPaint)
            canvas.drawCircle(x, top + cellSize * 1.1f, dotRadius, lightLinePaint)
        }
    }

    /** The die is blank until it is rolled. */
    private fun drawDie(canvas: Canvas, x: Float, y: Float) {
        val half = cellSize * 1.1f
        val corner = cellSize * 0.35f
        canvas.drawRoundRect(x - half, y - half, x + half, y + half, corner, corner, fieldPaint)
        canvas.drawRoundRect(x - half, y - half, x + half, y + half, corner, corner, outlinePaint)

        val value = session.shownRoll ?: return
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
        val halfWidth = cellSize * 2.8f
        val itemHeight = cellSize * 1.2f
        val step = cellSize * 1.6f
        var top = (height - items.size * step) / 2 + cellSize * 0.4f

        val winner = session.winner
        val title = if (winner == null) pausedText else winTexts[winner.ordinal]
        canvas.drawText(title, center, top - cellSize * 0.7f, titlePaint)

        for (index in items.indices) {
            val isSelected = index == session.selectedMenuIndex
            val corner = itemHeight / 2
            val background = if (isSelected) fieldPaint else panelPaint
            // The selected item is also wider, so it does not stand out by color alone.
            val half = if (isSelected) halfWidth * 1.15f else halfWidth
            canvas.drawRoundRect(center - half, top, center + half, top + itemHeight, corner, corner, background)
            canvas.drawText(
                menuTexts[items[index].ordinal], center, top + itemHeight * 0.68f,
                if (isSelected) darkTextPaint else textPaint,
            )
            top += step
        }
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

        const val SELECTED_SCALE = 1.25f

        val COLORS = PlayerColor.entries

        val PlayerColor.colorRes: Int
            get() = when (this) {
                PlayerColor.RED -> R.color.player_red
                PlayerColor.BLUE -> R.color.player_blue
                PlayerColor.YELLOW -> R.color.player_yellow
                PlayerColor.GREEN -> R.color.player_green
            }

        val PlayerColor.nameRes: Int
            get() = when (this) {
                PlayerColor.RED -> R.string.red
                PlayerColor.BLUE -> R.string.blue
                PlayerColor.YELLOW -> R.string.yellow
                PlayerColor.GREEN -> R.string.green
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

        val MenuItem.textRes: Int
            get() = when (this) {
                MenuItem.CONTINUE -> R.string.menu_continue
                MenuItem.NEW_GAME -> R.string.menu_new_game
                MenuItem.QUIT -> R.string.menu_quit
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
