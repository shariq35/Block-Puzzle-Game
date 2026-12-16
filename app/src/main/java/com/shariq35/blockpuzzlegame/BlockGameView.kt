package com.shariq35.blockpuzzlegame

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.roundToInt
import kotlin.random.Random

class BlockGameView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var onScoreChanged: ((Int) -> Unit)? = null
    var onGameOver: (() -> Unit)? = null

    private val gridSize = 8
    private val grid = Array(gridSize) { IntArray(gridSize) }

    private var score = 0
    private var gameOver = false

    private val colors = listOf(
        Color.parseColor("#38BDF8"),
        Color.parseColor("#F43F5E"),
        Color.parseColor("#10B981"),
        Color.parseColor("#F59E0B"),
        Color.parseColor("#A855F7"),
        Color.parseColor("#FB923C")
    )

    private val shapes = listOf(
        arrayOf(intArrayOf(1)),
        arrayOf(intArrayOf(1, 1)),
        arrayOf(intArrayOf(1), intArrayOf(1)),
        arrayOf(intArrayOf(1, 1, 1)),
        arrayOf(intArrayOf(1), intArrayOf(1), intArrayOf(1)),
        arrayOf(intArrayOf(1, 1), intArrayOf(1, 1)),
        arrayOf(
            intArrayOf(1, 1, 1),
            intArrayOf(1, 1, 1),
            intArrayOf(1, 1, 1)
        ),
        arrayOf(
            intArrayOf(1, 0),
            intArrayOf(1, 0),
            intArrayOf(1, 1)
        ),
        arrayOf(
            intArrayOf(0, 1),
            intArrayOf(0, 1),
            intArrayOf(1, 1)
        ),
        arrayOf(
            intArrayOf(1, 1, 1),
            intArrayOf(0, 1, 0)
        ),
        arrayOf(
            intArrayOf(1, 1, 0),
            intArrayOf(0, 1, 1)
        ),
        arrayOf(intArrayOf(1, 1, 1, 1))
    )

    data class Piece(
        val shape: Array<IntArray>,
        val color: Int,
        var used: Boolean = false
    )

    private val tray = arrayOfNulls<Piece>(3)

    private var draggedIndex = -1
    private var dragX = 0f
    private var dragY = 0f

    private val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1E293B")
    }

    private val boardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0B1120")
    }

    private val ghostPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#475569")
        alpha = 140
    }

    private var boardLeft = 0f
    private var boardTop = 0f
    private var cellSize = 0f
    private var trayTop = 0f

    init {
        refillTray()
    }

    // Reset Game
    fun resetGame() {
        for (r in 0 until gridSize) {
            grid[r].fill(0)
        }

        score = 0
        gameOver = false
        draggedIndex = -1

        onScoreChanged?.invoke(score)

        refillTray()
        invalidate()
    }

    // Generate 3 random blocks
    private fun refillTray() {
        for (i in 0 until 3) {
            val shape = shapes[Random.nextInt(shapes.size)]
            val color = colors[Random.nextInt(colors.size)]

            tray[i] = Piece(shape, color)
        }

        checkGameOver()
        invalidate()
    }

    override fun onSizeChanged(
        w: Int,
        h: Int,
        oldw: Int,
        oldh: Int
    ) {
        super.onSizeChanged(w, h, oldw, oldh)

        val availableWidth = w * 0.94f
        val maxBoardHeight = h * 0.68f

        val boardSize = minOf(availableWidth, maxBoardHeight)

        cellSize = boardSize / gridSize

        boardLeft = (w - boardSize) / 2f
        boardTop = h * 0.03f

        trayTop = boardTop + boardSize + (h * 0.05f)

        checkGameOver()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        if (cellSize <= 0f) return

        val boardSize = cellSize * gridSize
        val pad = cellSize * 0.07f
        val radius = cellSize * 0.18f

        // Board background
        canvas.drawRoundRect(
            boardLeft - pad,
            boardTop - pad,
            boardLeft + boardSize + pad,
            boardTop + boardSize + pad,
            radius * 1.5f,
            radius * 1.5f,
            boardBgPaint
        )

        // Draw board cells
        for (r in 0 until gridSize) {
            for (c in 0 until gridSize) {

                val left = boardLeft + c * cellSize + pad
                val top = boardTop + r * cellSize + pad
                val right = boardLeft + (c + 1) * cellSize - pad
                val bottom = boardTop + (r + 1) * cellSize - pad

                val color = grid[r][c]

                if (color == 0) {
                    canvas.drawRoundRect(
                        left, top, right, bottom,
                        radius, radius, emptyPaint
                    )
                } else {
                    cellPaint.color = color

                    canvas.drawRoundRect(
                        left, top, right, bottom,
                        radius, radius, cellPaint
                    )
                }
            }
        }

        // Ghost preview
        if (draggedIndex != -1) {

            val piece = tray[draggedIndex]

            if (piece != null) {

                val target = getTargetGridPos(piece)

                if (target != null &&
                    canPlace(piece.shape, target.first, target.second)
                ) {

                    for (r in piece.shape.indices) {
                        for (c in piece.shape[r].indices) {

                            if (piece.shape[r][c] == 1) {

                                val gr = target.first + r
                                val gc = target.second + c

                                val left = boardLeft + gc * cellSize + pad
                                val top = boardTop + gr * cellSize + pad
                                val right = boardLeft + (gc + 1) * cellSize - pad
                                val bottom = boardTop + (gr + 1) * cellSize - pad

                                canvas.drawRoundRect(
                                    left, top, right, bottom,
                                    radius, radius, ghostPaint
                                )
                            }
                        }
                    }
                }
            }
        }

        // Draw 3 tray blocks
        val slotWidth = width / 3f
        val miniCell = cellSize * 0.55f
        val miniPad = miniCell * 0.08f
        val miniRadius = miniCell * 0.18f

        for (i in 0 until 3) {

            if (i == draggedIndex) continue

            val piece = tray[i] ?: continue

            if (piece.used) continue

            val rows = piece.shape.size
            val cols = piece.shape[0].size

            val pieceW = cols * miniCell
            val pieceH = rows * miniCell

            val startX = slotWidth * i +
                    (slotWidth - pieceW) / 2f

            val startY = trayTop +
                    (height - trayTop - pieceH) / 2f

            cellPaint.color = piece.color

            for (r in 0 until rows) {
                for (c in 0 until cols) {

                    if (piece.shape[r][c] == 1) {

                        val l = startX + c * miniCell + miniPad
                        val t = startY + r * miniCell + miniPad
                        val ri = startX + (c + 1) * miniCell - miniPad
                        val b = startY + (r + 1) * miniCell - miniPad

                        canvas.drawRoundRect(
                            l, t, ri, b,
                            miniRadius, miniRadius, cellPaint
                        )
                    }
                }
            }
        }

        // Draw dragged block
        if (draggedIndex != -1) {

            val piece = tray[draggedIndex]

            if (piece != null) {

                val rows = piece.shape.size
                val cols = piece.shape[0].size

                val pieceW = cols * cellSize
                val pieceH = rows * cellSize

                val startX = dragX - pieceW / 2f
                val startY = dragY - pieceH - cellSize * 1.2f

                cellPaint.color = piece.color

                for (r in 0 until rows) {
                    for (c in 0 until cols) {

                        if (piece.shape[r][c] == 1) {

                            val l = startX + c * cellSize + pad
                            val t = startY + r * cellSize + pad
                            val ri = startX + (c + 1) * cellSize - pad
                            val b = startY + (r + 1) * cellSize - pad

                            canvas.drawRoundRect(
                                l, t, ri, b,
                                radius, radius, cellPaint
                            )
                        }
                    }
                }
            }
        }
    }

    // Find board position
    private fun getTargetGridPos(
        piece: Piece
    ): Pair<Int, Int>? {

        if (cellSize <= 0f) return null

        val rows = piece.shape.size
        val cols = piece.shape[0].size

        val pieceW = cols * cellSize
        val pieceH = rows * cellSize

        val startX = dragX - pieceW / 2f
        val startY = dragY - pieceH - cellSize * 1.2f

        val col = ((startX - boardLeft) / cellSize).roundToInt()
        val row = ((startY - boardTop) / cellSize).roundToInt()

        return Pair(row, col)
    }

    // Check block placement
    private fun canPlace(
        shape: Array<IntArray>,
        startRow: Int,
        startCol: Int
    ): Boolean {

        for (r in shape.indices) {
            for (c in shape[r].indices) {

                if (shape[r][c] == 1) {

                    val gr = startRow + r
                    val gc = startCol + c

                    if (gr < 0 || gr >= gridSize ||
                        gc < 0 || gc >= gridSize
                    ) {
                        return false
                    }

                    if (grid[gr][gc] != 0) {
                        return false
                    }
                }
            }
        }

        return true
    }

    // Place block
    private fun placePiece(
        piece: Piece,
        startRow: Int,
        startCol: Int
    ) {

        var placedBlocks = 0

        for (r in piece.shape.indices) {
            for (c in piece.shape[r].indices) {

                if (piece.shape[r][c] == 1) {

                    grid[startRow + r][startCol + c] = piece.color
                    placedBlocks++
                }
            }
        }

        score += placedBlocks * 10

        clearCompletedLines()

        onScoreChanged?.invoke(score)
    }

    // Clear completed rows and columns
    private fun clearCompletedLines() {

        val fullRows = mutableListOf<Int>()
        val fullCols = mutableListOf<Int>()

        for (r in 0 until gridSize) {
            if ((0 until gridSize).all { c ->
                    grid[r][c] != 0
                }) {
                fullRows.add(r)
            }
        }

        for (c in 0 until gridSize) {
            if ((0 until gridSize).all { r ->
                    grid[r][c] != 0
                }) {
                fullCols.add(c)
            }
        }

        // Clear rows
        for (r in fullRows) {
            for (c in 0 until gridSize) {
                grid[r][c] = 0
            }
        }

        // Clear columns
        for (c in fullCols) {
            for (r in 0 until gridSize) {
                grid[r][c] = 0
            }
        }

        val clearedLines = fullRows.size + fullCols.size

        if (clearedLines > 0) {
            score += clearedLines * 100
            onScoreChanged?.invoke(score)
        }
    }

    // Check if any current block can fit
    private fun checkGameOver() {

        if (gameOver || cellSize <= 0f) return

        val hasMove = tray.any { piece ->

            piece != null && !piece.used &&
                    (0 until gridSize).any { r ->
                        (0 until gridSize).any { c ->
                            canPlace(piece.shape, r, c)
                        }
                    }
        }

        if (!hasMove) {
            gameOver = true
            onGameOver?.invoke()
        }
    }

    // Touch and drag-drop controls
    override fun onTouchEvent(event: MotionEvent): Boolean {

        if (gameOver) return true

        val slotWidth = width / 3f

        when (event.action) {

            MotionEvent.ACTION_DOWN -> {

                if (event.y < trayTop) return false

                val index = (event.x / slotWidth).toInt()
                    .coerceIn(0, 2)

                val piece = tray[index] ?: return false

                if (piece.used) return false

                draggedIndex = index
                dragX = event.x
                dragY = event.y

                parent?.requestDisallowInterceptTouchEvent(true)

                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {

                if (draggedIndex != -1) {

                    dragX = event.x
                    dragY = event.y

                    invalidate()
                }

                return true
            }

            MotionEvent.ACTION_UP -> {

                if (draggedIndex != -1) {

                    val index = draggedIndex
                    val piece = tray[index]

                    if (piece != null) {

                        val target = getTargetGridPos(piece)

                        if (target != null &&
                            canPlace(
                                piece.shape,
                                target.first,
                                target.second
                            )
                        ) {

                            placePiece(
                                piece,
                                target.first,
                                target.second
                            )

                            piece.used = true

                            if (tray.all {
                                    it == null || it.used
                                }
                            ) {
                                refillTray()
                            } else {
                                checkGameOver()
                            }
                        }
                    }

                    draggedIndex = -1

                    invalidate()
                }

                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }

            MotionEvent.ACTION_CANCEL -> {

                draggedIndex = -1

                parent?.requestDisallowInterceptTouchEvent(false)

                invalidate()
                return true
            }
        }

        return true
    }
}
