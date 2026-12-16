package com.shariq35.blockpuzzlegame

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

class BlockGameView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private data class Piece(
        var shape: List<Pair<Int, Int>>,
        val color: Int,
        var gemRow: Int = -1,
        var gemCol: Int = -1,
        var gemType: Int = 0,
        var used: Boolean = false
    )

    private data class Particle(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var life: Int,
        val color: Int
    )

    var onScoreChanged: ((Int) -> Unit)? = null
    var onLevelChanged: ((Int) -> Unit)? = null
    var onPowerUpsChanged: ((Int, Int, Boolean) -> Unit)? = null
    var onGameOver: (() -> Unit)? = null
    var onLevelComplete: ((Int) -> Unit)? = null

    var currentScore: Int = 0
        private set

    var currentLevel: Int = 1
        private set

    private val boardSize = 8
    private val board = Array(boardSize) { IntArray(boardSize) }
    private val gemBoard = Array(boardSize) { IntArray(boardSize) }
    private val tray = arrayOfNulls<Piece>(3)
    private val particles = mutableListOf<Particle>()
    private val random = Random(System.currentTimeMillis())

    private val blockColors = intArrayOf(
        Color.rgb(49, 170, 255),
        Color.rgb(255, 157, 55),
        Color.rgb(161, 104, 255),
        Color.rgb(49, 210, 151),
        Color.rgb(255, 91, 125),
        Color.rgb(255, 211, 72)
    )

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.DEFAULT_BOLD
    }

    private var boardLeft = 0f
    private var boardTop = 0f
    private var cell = 0f
    private var trayTop = 0f
    private var dragging = -1
    private var fingerX = 0f
    private var fingerY = 0f

    private var rotateCharges = 2
    private var bombCharges = 1
    private var bombModeActive = false
    private var gameOver = false
    private var levelComplete = false
    private var combo = 0
    private var greenLeft = 1
    private var goldLeft = 2

    init {
        isClickable = true
        setLayerType(View.LAYER_TYPE_SOFTWARE, null)
    }

    fun resetGame() {
        currentScore = 0
        currentLevel = 1
        rotateCharges = 2
        bombCharges = 1
        bombModeActive = false
        gameOver = false
        levelComplete = false
        combo = 0
        onScoreChanged?.invoke(currentScore)
        startLevel(1)
    }

    fun nextLevel() {
        if (!levelComplete) return
        startLevel(currentLevel + 1)
    }

    private fun startLevel(level: Int) {
        currentLevel = level
        gameOver = false
        levelComplete = false
        combo = 0
        greenLeft = 1 + currentLevel / 2
        goldLeft = 2 + currentLevel / 2

        for (r in 0 until boardSize) {
            board[r].fill(0)
            gemBoard[r].fill(0)
        }

        val obstacleCount = min(18, 4 + currentLevel)
        var placed = 0
        while (placed < obstacleCount) {
            val r = random.nextInt(boardSize)
            val c = random.nextInt(boardSize)
            if (board[r][c] == 0) {
                board[r][c] = blockColors.random()
                placed++
            }
        }

        refillTray()
        onLevelChanged?.invoke(currentLevel)
        onScoreChanged?.invoke(currentScore)
        notifyPowerUps()
        invalidate()
    }

    private fun shapes(): List<List<Pair<Int, Int>>> = listOf(
        listOf(0 to 0),
        listOf(0 to 0, 0 to 1),
        listOf(0 to 0, 1 to 0),
        listOf(0 to 0, 0 to 1, 0 to 2),
        listOf(0 to 0, 1 to 0, 2 to 0),
        listOf(0 to 0, 0 to 1, 1 to 0, 1 to 1),
        listOf(0 to 0, 1 to 0, 2 to 0, 2 to 1),
        listOf(0 to 0, 0 to 1, 0 to 2, 1 to 1),
        listOf(0 to 0, 0 to 1, 1 to 1, 1 to 2),
        listOf(0 to 1, 1 to 0, 1 to 1, 1 to 2),
        listOf(0 to 0, 0 to 1, 0 to 2, 0 to 3),
        listOf(0 to 0, 1 to 0, 2 to 0, 3 to 0)
    )

    private fun refillTray() {
        for (i in 0..2) {
            val shape = shapes().random()
            var gemRow = -1
            var gemCol = -1
            var gemType = 0

            if (random.nextFloat() < 0.45f) {
                val gemCell = shape.random()
                gemRow = gemCell.first
                gemCol = gemCell.second
                gemType = if (random.nextBoolean()) 1 else 2
            }

            tray[i] = Piece(
                shape = shape,
                color = blockColors.random(),
                gemRow = gemRow,
                gemCol = gemCol,
                gemType = gemType
            )
        }
        checkGameOver()
        invalidate()
    }

    private fun canPlace(shape: List<Pair<Int, Int>>, row: Int, col: Int): Boolean {
        for ((dr, dc) in shape) {
            val r = row + dr
            val c = col + dc
            if (r !in 0 until boardSize || c !in 0 until boardSize) return false
            if (board[r][c] != 0) return false
        }
        return true
    }

    private fun targetPosition(piece: Piece): Pair<Int, Int> {
        val col = floor((fingerX - boardLeft) / cell).toInt()
        val row = floor((fingerY - boardTop) / cell).toInt()
        val minRow = piece.shape.minOf { it.first }
        val minCol = piece.shape.minOf { it.second }
        val maxRow = piece.shape.maxOf { it.first }
        val maxCol = piece.shape.maxOf { it.second }

        val anchorRow = row - (maxRow - minRow) / 2
        val anchorCol = col - (maxCol - minCol) / 2
        return anchorRow to anchorCol
    }

    private fun placePiece(piece: Piece, row: Int, col: Int) {
        for ((dr, dc) in piece.shape) {
            val r = row + dr
            val c = col + dc
            board[r][c] = piece.color
            if (dr == piece.gemRow && dc == piece.gemCol && piece.gemType != 0) {
                gemBoard[r][c] = piece.gemType
            }
        }

        currentScore += piece.shape.size * 10

        val fullRows = (0 until boardSize).filter { r ->
            (0 until boardSize).all { c -> board[r][c] != 0 }
        }
        val fullCols = (0 until boardSize).filter { c ->
            (0 until boardSize).all { r -> board[r][c] != 0 }
        }

        var clearedLines = 0

        for (r in fullRows) {
            for (c in 0 until boardSize) {
                collectGem(gemBoard[r][c])
                board[r][c] = 0
                gemBoard[r][c] = 0
            }
            clearedLines++
        }

        for (c in fullCols) {
            for (r in 0 until boardSize) {
                collectGem(gemBoard[r][c])
                board[r][c] = 0
                gemBoard[r][c] = 0
            }
            clearedLines++
        }

        if (clearedLines > 0) {
            combo++
            currentScore += clearedLines * 100 * combo
            createBurst(
                boardLeft + (col + 1) * cell,
                boardTop + (row + 1) * cell
            )
            haptic(3)
        } else {
            combo = 0
            haptic(1)
        }

        onScoreChanged?.invoke(currentScore)

        if (greenLeft <= 0 && goldLeft <= 0) {
            levelComplete = true
            post { onLevelComplete?.invoke(currentLevel) }
        }

        invalidate()
    }

    private fun collectGem(type: Int) {
        when (type) {
            1 -> if (greenLeft > 0) greenLeft--
            2 -> if (goldLeft > 0) goldLeft--
        }
    }

    fun rotateTrayPieces() {
        if (rotateCharges <= 0 || gameOver || levelComplete) return

        tray.forEach { piece ->
            if (piece != null && !piece.used) {
                val maxCol = piece.shape.maxOf { it.second }
                val oldGemRow = piece.gemRow
                val oldGemCol = piece.gemCol

                piece.shape = piece.shape.map { (r, c) ->
                    c to (maxCol - r)
                }

                if (oldGemRow >= 0 && oldGemCol >= 0) {
                    piece.gemRow = oldGemCol
                    piece.gemCol = maxCol - oldGemRow
                }
            }
        }

        rotateCharges--
        haptic(2)
        notifyPowerUps()
        checkGameOver()
        invalidate()
    }

    fun toggleBombMode() {
        if (gameOver || levelComplete) return
        if (bombCharges <= 0 && !bombModeActive) return

        bombModeActive = !bombModeActive
        notifyPowerUps()
        invalidate()
    }

    private fun detonateBombAt(row: Int, col: Int) {
        if (bombCharges <= 0 || gameOver || levelComplete) return

        var removed = 0
        for (r in max(0, row - 1)..min(boardSize - 1, row + 1)) {
            for (c in max(0, col - 1)..min(boardSize - 1, col + 1)) {
                if (board[r][c] != 0) {
                    collectGem(gemBoard[r][c])
                    board[r][c] = 0
                    gemBoard[r][c] = 0
                    removed++
                }
            }
        }

        currentScore += removed * 5
        bombCharges--
        bombModeActive = false
        onScoreChanged?.invoke(currentScore)
        notifyPowerUps()
        haptic(3)

        if (greenLeft <= 0 && goldLeft <= 0) {
            levelComplete = true
            post { onLevelComplete?.invoke(currentLevel) }
        } else {
            checkGameOver()
        }

        invalidate()
    }

    private fun notifyPowerUps() {
        onPowerUpsChanged?.invoke(rotateCharges, bombCharges, bombModeActive)
    }

    private fun checkGameOver() {
        if (gameOver || levelComplete) return

        val anyMoveAvailable = tray.any { piece ->
            piece != null && !piece.used &&
                (0 until boardSize).any { r ->
                    (0 until boardSize).any { c ->
                        canPlace(piece.shape, r, c)
                    }
                }
        }

        if (!anyMoveAvailable && rotateCharges <= 0 && bombCharges <= 0) {
            gameOver = true
            post { onGameOver?.invoke() }
        }
    }

    private fun haptic(type: Int) {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                manager.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val duration = if (type == 3) 55L else 18L
                vibrator.vibrate(
                    VibrationEffect.createOneShot(
                        duration,
                        VibrationEffect.DEFAULT_AMPLITUDE
                    )
                )
            }
        } catch (_: Exception) {
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.rgb(12, 22, 42))

        val availableWidth = width - dp(28)
        val availableHeight = height * 0.61f
        val boardPixels = min(availableWidth.toFloat(), availableHeight)
        cell = boardPixels / boardSize
        boardLeft = (width - boardPixels) / 2f
        boardTop = dp(18).toFloat()
        trayTop = boardTop + boardPixels + dp(68)

        paint.color = Color.rgb(24, 39, 64)
        canvas.drawRoundRect(
            RectF(
                boardLeft - dp(7),
                boardTop - dp(7),
                boardLeft + boardPixels + dp(7),
                boardTop + boardPixels + dp(7)
            ),
            dp(16).toFloat(),
            dp(16).toFloat(),
            paint
        )

        for (r in 0 until boardSize) {
            for (c in 0 until boardSize) {
                val x = boardLeft + c * cell
                val y = boardTop + r * cell

                paint.color = Color.rgb(35, 53, 79)
                canvas.drawRoundRect(
                    RectF(x + 2, y + 2, x + cell - 2, y + cell - 2),
                    dp(5).toFloat(),
                    dp(5).toFloat(),
                    paint
                )

                if (board[r][c] != 0) {
                    drawBlock(canvas, x, y, cell, board[r][c])
                    if (gemBoard[r][c] != 0) {
                        drawGem(
                            canvas,
                            x + cell / 2,
                            y + cell / 2,
                            cell * 0.22f,
                            gemBoard[r][c]
                        )
                    }
                }
            }
        }

        textPaint.textSize = sp(15f)
        textPaint.color = Color.WHITE
        canvas.drawText(
            "GREEN: $greenLeft       GOLD: $goldLeft",
            width / 2f,
            boardTop + boardPixels + dp(34),
            textPaint
        )

        val trayY = min(trayTop, height - dp(105).toFloat())
        val slotWidth = width / 3f

        for (i in 0..2) {
            val piece = tray[i] ?: continue
            if (piece.used || i == dragging) continue
            drawTrayPiece(
                canvas,
                piece,
                slotWidth * i + slotWidth / 2f,
                trayY + dp(35),
                0.48f
            )
        }

        if (dragging >= 0) {
            tray[dragging]?.let {
                drawTrayPiece(canvas, it, fingerX, fingerY - dp(58), 0.76f)
            }
        }

        if (bombModeActive) {
            textPaint.color = Color.YELLOW
            textPaint.textSize = sp(15f)
            canvas.drawText(
                "TAP A BOARD BLOCK TO DROP BOMB",
                width / 2f,
                height - dp(12).toFloat(),
                textPaint
            )
        }

        drawParticles(canvas)
    }

    private fun drawTrayPiece(
        canvas: Canvas,
        piece: Piece,
        centerX: Float,
        centerY: Float,
        scale: Float
    ) {
        val maxRow = piece.shape.maxOf { it.first }
        val maxCol = piece.shape.maxOf { it.second }
        val unit = min(cell * 0.48f, dp(23).toFloat()) * scale
        val totalWidth = (maxCol + 1) * unit
        val totalHeight = (maxRow + 1) * unit
        val startX = centerX - totalWidth / 2f
        val startY = centerY - totalHeight / 2f

        piece.shape.forEach { (r, c) ->
            val x = startX + c * unit
            val y = startY + r * unit
            drawBlock(canvas, x, y, unit, piece.color)
            if (r == piece.gemRow && c == piece.gemCol && piece.gemType != 0) {
                drawGem(canvas, x + unit / 2, y + unit / 2, unit * 0.22f, piece.gemType)
            }
        }
    }

    private fun drawBlock(canvas: Canvas, x: Float, y: Float, size: Float, color: Int) {
        paint.color = Color.argb(95, 0, 0, 0)
        canvas.drawRoundRect(
            RectF(x + 2, y + 4, x + size - 1, y + size - 1),
            dp(5).toFloat(),
            dp(5).toFloat(),
            paint
        )

        paint.color = color
        canvas.drawRoundRect(
            RectF(x + 1, y + 1, x + size - 3, y + size - 4),
            dp(5).toFloat(),
            dp(5).toFloat(),
            paint
        )

        paint.color = Color.argb(90, 255, 255, 255)
        canvas.drawRoundRect(
            RectF(
                x + 4,
                y + 3,
                x + size - 7,
                y + max(5f, size * 0.22f)
            ),
            dp(3).toFloat(),
            dp(3).toFloat(),
            paint
        )
    }

    private fun drawGem(canvas: Canvas, centerX: Float, centerY: Float, radius: Float, type: Int) {
        val path = Path()

        if (type == 1) {
            path.moveTo(centerX, centerY - radius)
            path.lineTo(centerX + radius, centerY + radius)
            path.lineTo(centerX - radius, centerY + radius)
            path.close()
            paint.color = Color.GREEN
        } else {
            for (i in 0..5) {
                val angle = Math.PI / 3.0 * i - Math.PI / 2.0
                val x = centerX + (cos(angle) * radius).toFloat()
                val y = centerY + (sin(angle) * radius).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            paint.color = Color.YELLOW
        }

        canvas.drawPath(path, paint)
    }

    private fun createBurst(x: Float, y: Float) {
        repeat(18) {
            val angle = random.nextFloat() * 6.28f
            val speed = 2f + random.nextFloat() * 5f
            particles.add(
                Particle(
                    x = x,
                    y = y,
                    vx = cos(angle) * speed,
                    vy = sin(angle) * speed,
                    life = 28,
                    color = blockColors.random()
                )
            )
        }
    }

    private fun drawParticles(canvas: Canvas) {
        val iterator = particles.iterator()

        while (iterator.hasNext()) {
            val particle = iterator.next()
            paint.color = particle.color
            paint.alpha = (255 * particle.life / 28f).toInt().coerceIn(0, 255)
            canvas.drawCircle(particle.x, particle.y, dp(4).toFloat(), paint)

            particle.x += particle.vx
            particle.y += particle.vy
            particle.vy += 0.12f
            particle.life--

            if (particle.life <= 0) iterator.remove()
        }

        paint.alpha = 255
        if (particles.isNotEmpty()) postInvalidateOnAnimation()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                fingerX = event.x
                fingerY = event.y

                if (gameOver || levelComplete) return true

                if (bombModeActive) {
                    if (cell > 0f) {
                        val col = floor((event.x - boardLeft) / cell).toInt()
                        val row = floor((event.y - boardTop) / cell).toInt()
                        if (row in 0 until boardSize && col in 0 until boardSize) {
                            detonateBombAt(row, col)
                        }
                    }
                    return true
                }

                val slotWidth = width / 3f
                val trayY = min(trayTop, height - dp(105).toFloat())

                if (event.y >= trayY - dp(20)) {
                    val index = (event.x / slotWidth).toInt().coerceIn(0, 2)
                    if (tray[index] != null && tray[index]?.used == false) {
                        dragging = index
                        parent?.requestDisallowInterceptTouchEvent(true)
                        invalidate()
                    }
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (dragging >= 0) {
                    fingerX = event.x
                    fingerY = event.y
                    invalidate()
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                if (dragging >= 0) {
                    val piece = tray[dragging]
                    if (piece != null && cell > 0f) {
                        val position = targetPosition(piece)
                        if (canPlace(piece.shape, position.first, position.second)) {
                            placePiece(piece, position.first, position.second)
                            piece.used = true

                            if (tray.all { it == null || it.used }) {
                                refillTray()
                            } else {
                                checkGameOver()
                            }
                        }
                    }

                    dragging = -1
                    invalidate()
                }

                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                dragging = -1
                parent?.requestDisallowInterceptTouchEvent(false)
                invalidate()
                return true
            }
        }

        return true
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun sp(value: Float): Float =
        value * resources.displayMetrics.scaledDensity
}
