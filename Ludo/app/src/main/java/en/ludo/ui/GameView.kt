package en.ludo.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import en.ludo.R
import en.ludo.rules.PlayerColor

/** Draws the board. The background around it is the window background. */
class GameView(context: Context) : View(context) {

    private val boardPaint = fillPaint(context.getColor(R.color.board))
    private val fieldPaint = fillPaint(context.getColor(R.color.field))
    private val linePaint = strokePaint(context.getColor(R.color.line))
    private val outlinePaint = strokePaint(context.getColor(R.color.line))
    private val colorPaints = PlayerColor.entries.map { fillPaint(context.getColor(it.colorRes)) }

    private val trackPath = Path()
    private var boardLeft = 0f
    private var boardTop = 0f
    private var boardSize = 0f
    private var cellSize = 0f

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        boardSize = minOf(w, h) * (1 - 2 * SCREEN_MARGIN)
        boardLeft = (w - boardSize) / 2
        boardTop = (h - boardSize) / 2
        cellSize = boardSize / (BoardGeometry.GRID_SIZE + 2 * BOARD_PADDING)

        linePaint.strokeWidth = cellSize * 0.08f
        outlinePaint.strokeWidth = cellSize * 0.05f

        trackPath.rewind()
        BoardGeometry.track.forEachIndexed { index, cell ->
            if (index == 0) trackPath.moveTo(centerX(cell), centerY(cell))
            else trackPath.lineTo(centerX(cell), centerY(cell))
        }
        trackPath.close()
    }

    override fun onDraw(canvas: Canvas) {
        val corner = cellSize * 0.5f
        canvas.drawRoundRect(
            boardLeft, boardTop, boardLeft + boardSize, boardTop + boardSize,
            corner, corner, boardPaint,
        )
        canvas.drawPath(trackPath, linePaint)

        // Indexed loops, because iterators would allocate on every frame.
        for (index in BoardGeometry.track.indices) {
            drawField(canvas, BoardGeometry.track[index], fieldPaint)
        }
        for (index in colorPaints.indices) {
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

    private fun centerX(cell: Cell) = boardLeft + (BOARD_PADDING + cell.column + 0.5f) * cellSize

    private fun centerY(cell: Cell) = boardTop + (BOARD_PADDING + cell.row + 0.5f) * cellSize

    private companion object {
        const val SCREEN_MARGIN = 0.05f

        // In cells.
        const val BOARD_PADDING = 0.25f
        const val FIELD_RADIUS = 0.4f
        const val RING_HOLE_RADIUS = 0.24f

        val COLORS = PlayerColor.entries

        val PlayerColor.colorRes: Int
            get() = when (this) {
                PlayerColor.RED -> R.color.player_red
                PlayerColor.BLUE -> R.color.player_blue
                PlayerColor.YELLOW -> R.color.player_yellow
                PlayerColor.GREEN -> R.color.player_green
            }

        fun fillPaint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

        fun strokePaint(color: Int) = fillPaint(color).apply { style = Paint.Style.STROKE }
    }
}
