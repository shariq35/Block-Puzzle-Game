package com.shariq35.blockpuzzlegame

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.media.AudioManager
import android.media.ToneGenerator
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

class BlockGameView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var onScoreChanged: ((Int) -> Unit)? = null
    var onLevelChanged: ((Int) -> Unit)? = null
    var onGemChanged: ((Int, Int) -> Unit)? = null
    var onGameOver: (() -> Unit)? = null
    var onLevelCompleted: (() -> Unit)? = null

    private val n = 8
    private val board = Array(n) { IntArray(n) }
    private val gems = Array(n) { IntArray(n) } // 0 none, 1 green, 2 gold
    private var score = 0
    private var level = 1
    private var greenLeft = 1
    private var goldLeft = 2
    private var combo = 0
    private var gameOver = false
    private var levelComplete = false

    private data class Piece(
        val shape: Array<IntArray>,
        val color: Int,
        val gemRow: Int = -1,
        val gemCol: Int = -1,
        val gemType: Int = 0,
        var used: Boolean = false
    )

    private data class Particle(
        var x: Float, var y: Float, val color: Int,
        var vx: Float, var vy: Float, var life: Float = 1f
    )

    private val colors = intArrayOf(
        Color.rgb(239, 55, 70), Color.rgb(52, 125, 235),
        Color.rgb(39, 194, 190), Color.rgb(102, 190, 65),
        Color.rgb(151, 91, 220), Color.rgb(245, 145, 35),
        Color.rgb(245, 195, 48)
    )

    private val shapes = listOf(
        arrayOf(intArrayOf(1)),
        arrayOf(intArrayOf(1, 1)),
        arrayOf(intArrayOf(1), intArrayOf(1)),
        arrayOf(intArrayOf(1, 1, 1)),
        arrayOf(intArrayOf(1), intArrayOf(1), intArrayOf(1)),
        arrayOf(intArrayOf(1, 1), intArrayOf(1, 1)),
        arrayOf(intArrayOf(1, 1, 1), intArrayOf(1, 1, 1), intArrayOf(1, 1, 1)),
        arrayOf(intArrayOf(1, 0), intArrayOf(1, 0), intArrayOf(1, 1)),
        arrayOf(intArrayOf(0, 1), intArrayOf(0, 1), intArrayOf(1, 1)),
        arrayOf(intArrayOf(1, 1, 1), intArrayOf(0, 1, 0)),
        arrayOf(intArrayOf(1, 1, 0), intArrayOf(0, 1, 1)),
        arrayOf(intArrayOf(1, 1, 1, 1))
    )

    private val tray = arrayOfNulls<Piece>(3)
    private val particles = mutableListOf<Particle>()
    private var dragging = -1
    private var fingerX = 0f
    private var fingerY = 0f

    private var boardLeft = 0f
    private var boardTop = 0f
    private var cell = 0f
    private var trayTop = 0f
    private var goalTop = 0f

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(12, 27, 65) }
    private val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(25, 43, 91) }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(9, 20, 52)
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }
    private val ghostPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        alpha = 85
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.DEFAULT_BOLD
    }
    private val tone = try { ToneGenerator(AudioManager.STREAM_MUSIC, 65) } catch (_: Exception) { null }

    init {
        setLayerType(View.LAYER_TYPE_SOFTWARE, null)
        startLevel(1)
    }

    fun resetGame() {
        score = 0
        combo = 0
        startLevel(1)
        onScoreChanged?.invoke(score)
    }

    private fun startLevel(value: Int) {
        level = value
        gameOver = false
        levelComplete = false
        dragging = -1
        for (r in 0 until n) {
            board[r].fill(0)
            gems[r].fill(0)
        }

        greenLeft = 1 + (level / 3)
        goldLeft = 1 + ((level + 1) / 3)

        // A few fixed obstacles make each level feel like an adventure.
        val obstacleCount = min(5 + level, 15)
        var added = 0
        var tries = 0
        while (added < obstacleCount && tries < 150) {
            tries++
            val r = Random.nextInt(2, n)
            val c = Random.nextInt(n)
            if (board[r][c] == 0) {
                board[r][c] = colors.random()
                if (added == 0 || added == 3) gems[r][c] = 1
                if (added == 1 || added == 4) gems[r][c] = 2
                added++
            }
        }
        onLevelChanged?.invoke(level)
        onGemChanged?.invoke(greenLeft, goldLeft)
        refillTray()
        invalidate()
    }

    private fun refillTray() {
        for (i in 0..2) {
            val s = shapes.random()
            var gr = -1
            var gc = -1
            var gt = 0
            if ((greenLeft > 0 || goldLeft > 0) && Random.nextFloat() < 0.40f) {
                val cells = mutableListOf<Pair<Int, Int>>()
                for (r in s.indices) for (c in s[r].indices) {
                    if (s[r][c] == 1) cells.add(r to c)
                }
                val chosen = cells.random()
                gr = chosen.first
                gc = chosen.second
                gt = when {
                    greenLeft > 0 && goldLeft > 0 -> if (Random.nextBoolean()) 1 else 2
                    greenLeft > 0 -> 1
                    else -> 2
                }
            }
            tray[i] = Piece(s, colors.random(), gr, gc, gt)
        }
        checkGameOver()
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        goalTop = h * 0.015f
        val boardSize = min(w * 0.94f, h * 0.60f)
        cell = boardSize / n
        boardLeft = (w - boardSize) / 2f
        boardTop = h * 0.17f
        trayTop = boardTop + boardSize + h * 0.055f
        checkGameOver()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (cell <= 0f) return
        drawGoals(canvas)

        val size = cell * n
        canvas.drawRoundRect(
            boardLeft - 5f, boardTop - 5f,
            boardLeft + size + 5f, boardTop + size + 5f,
            13f, 13f, framePaint
        )

        for (r in 0 until n) for (c in 0 until n) {
            val l = boardLeft + c * cell
            val t = boardTop + r * cell
            canvas.drawRect(l, t, l + cell, t + cell, tilePaint)
            canvas.drawRect(l, t, l + cell, t + cell, borderPaint)
            if (board[r][c] != 0) {
                drawBlock(canvas, l + 2, t + 2, l + cell - 2, t + cell - 2,
                    board[r][c], gems[r][c])
            }
        }

        if (dragging >= 0) {
            val piece = tray[dragging]
            if (piece != null) {
                val pos = targetPosition(piece)
                if (pos != null && canPlace(piece.shape, pos.first, pos.second)) {
                    for (r in piece.shape.indices) for (c in piece.shape[r].indices) {
                        if (piece.shape[r][c] == 1) {
                            val l = boardLeft + (pos.second + c) * cell + 3
                            val t = boardTop + (pos.first + r) * cell + 3
                            canvas.drawRoundRect(l, t, l + cell - 6, t + cell - 6, 8f, 8f, ghostPaint)
                        }
                    }
                }
            }
        }

        val slot = width / 3f
        val mini = cell * 0.53f
        for (i in 0..2) {
            if (i == dragging) continue
            val piece = tray[i] ?: continue
            if (piece.used) continue
            drawPiece(canvas, piece, slot * i + slot / 2f, trayTop + (height - trayTop) / 2f, mini)
        }

        if (dragging >= 0) {
            tray[dragging]?.let {
                drawPiece(canvas, it, fingerX, fingerY - cell * 1.4f, cell)
            }
        }

        drawParticles(canvas)
    }

    private fun drawGoals(canvas: Canvas) {
        val y = goalTop + cell * 0.68f
        val left = width * 0.39f
        val right = width * 0.61f
        drawGem(canvas, left, y - cell * 0.12f, cell * 0.34f, 1)
        drawGem(canvas, right, y - cell * 0.12f, cell * 0.34f, 2)
        textPaint.textSize = cell * 0.43f
        textPaint.color = Color.WHITE
        canvas.drawText(greenLeft.toString(), left, y + cell * 0.62f, textPaint)
        canvas.drawText(goldLeft.toString(), right, y + cell * 0.62f, textPaint)
        textPaint.textSize = cell * 0.38f
        canvas.drawText("LEVEL $level", width / 2f, goalTop + cell * 0.15f, textPaint)
    }

    private fun drawPiece(canvas: Canvas, piece: Piece, centerX: Float, centerY: Float, unit: Float) {
        val rows = piece.shape.size
        val cols = piece.shape[0].size
        val startX = centerX - cols * unit / 2f
        val startY = centerY - rows * unit / 2f
        for (r in 0 until rows) for (c in 0 until cols) {
            if (piece.shape[r][c] == 1) {
                val gt = if (r == piece.gemRow && c == piece.gemCol) piece.gemType else 0
                val l = startX + c * unit + 1.5f
                val t = startY + r * unit + 1.5f
                drawBlock(canvas, l, t, l + unit - 3f, t + unit - 3f, piece.color, gt)
            }
        }
    }

    private fun drawBlock(canvas: Canvas, l: Float, t: Float, r: Float, b: Float, color: Int, gem: Int) {
        val rect = RectF(l, t, r, b)
        p.style = Paint.Style.FILL
        p.color = color
        canvas.drawRoundRect(rect, 5f, 5f, p)

        val light = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(2f, (r - l) * 0.09f)
         this.color = Color.argb(150, 255, 255, 255)
        }
        canvas.drawLine(l + 3, t + 3, r - 4, t + 3, light)
        canvas.drawLine(l + 3, t + 3, l + 3, b - 4, light)

        val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(2f, (r - l) * 0.10f)
          this.color = Color.argb(130, 0, 0, 0)
        }
        canvas.drawLine(r - 3, t + 3, r - 3, b - 3, shade)
        canvas.drawLine(l + 3, b - 3, r - 3, b - 3, shade)

        if (gem != 0) drawGem(canvas, (l + r) / 2, (t + b) / 2, (r - l) * 0.29f, gem)
    }

    private fun drawGem(canvas: Canvas, cx: Float, cy: Float, radius: Float, type: Int) {
        val path = Path()
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        if (type == 1) {
            path.moveTo(cx, cy - radius)
            path.lineTo(cx + radius * 0.88f, cy + radius * 0.65f)
            path.lineTo(cx - radius * 0.88f, cy + radius * 0.65f)
            path.close()
            fill.color = Color.rgb(35, 220, 85)
        } else {
            for (i in 0..6) {
                val a = Math.PI / 3.0 * i - Math.PI / 6.0
                val x = cx + (radius * 0.9f * kotlin.math.cos(a)).toFloat()
                val y = cy + (radius * 0.9f * kotlin.math.sin(a)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            fill.color = Color.rgb(255, 166, 20)
        }
        canvas.drawPath(path, fill)
        val shine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(1.5f, radius * 0.12f)
            color = Color.argb(190, 255, 255, 190)
        }
        canvas.drawPath(path, shine)
    }
 
    private fun targetPosition(piece: Piece): Pair<Int, Int>? {
        if (cell <= 0f) return null
        val rows = piece.shape.size
        val cols = piece.shape[0].size
        val x = fingerX - cols * cell / 2f
        val y = (fingerY - cell * 1.4f) - rows * cell / 2f
        val col = kotlin.math.round((x - boardLeft) / cell).toInt()
        val row = kotlin.math.round((y - boardTop) / cell).toInt()
        return row to col
    }
    
        private fun canPlace(shape: Array<IntArray>, sr: Int, sc: Int): Boolean {
        for (r in shape.indices) for (c in shape[r].indices) {
            if (shape[r][c] == 1) {
                val rr = sr + r
                val cc = sc + c
                if (rr !in 0 until n || cc !in 0 until n || board[rr][cc] != 0) return false
            }
        }
        return true
    }

    private fun placePiece(piece: Piece, sr: Int, sc: Int) {
        for (r in piece.shape.indices) for (c in piece.shape[r].indices) {
            if (piece.shape[r][c] == 1) {
                val rr = sr + r
                val cc = sc + c
                board[rr][cc] = piece.color
                if (r == piece.gemRow && c == piece.gemCol) gems[rr][cc] = piece.gemType
            }
        }
        score += piece.shape.sumOf { row -> row.count { it == 1 } } * 10
        val cleared = clearLines()
        if (cleared > 0) {
            combo++
            score += cleared * 100 + max(0, combo - 1) * 50
            tone?.startTone(ToneGenerator.TONE_PROP_ACK, 100)
        } else combo = 0
        onScoreChanged?.invoke(score)
        onGemChanged?.invoke(greenLeft, goldLeft)
        if (greenLeft <= 0 && goldLeft <= 0 && !levelComplete) {
            levelComplete = true
            postDelayed({
                onLevelCompleted?.invoke()
                startLevel(level + 1)
            }, 500)
        }
    }

    private fun clearLines(): Int {
        val rows = (0 until n).filter { r -> (0 until n).all { c -> board[r][c] != 0 } }
        val cols = (0 until n).filter { c -> (0 until n).all { r -> board[r][c] != 0 } }
        val toClear = mutableSetOf<Pair<Int, Int>>()
        rows.forEach { r -> for (c in 0 until n) toClear.add(r to c) }
        cols.forEach { c -> for (r in 0 until n) toClear.add(r to c) }

        for ((r, c) in toClear) {
            val g = gems[r][c]
            if (g == 1 && greenLeft > 0) greenLeft--
            if (g == 2 && goldLeft > 0) goldLeft--
            if (board[r][c] != 0) addBurst(board[r][c], boardLeft + (c + .5f) * cell, boardTop + (r + .5f) * cell)
            board[r][c] = 0
            gems[r][c] = 0
        }
        return rows.size + cols.size
    }

    private fun addBurst(color: Int, x: Float, y: Float) {
        repeat(7) {
            particles.add(Particle(x, y, color, Random.nextFloat() * 7f - 3.5f,
                Random.nextFloat() * -7f - 1f))
        }
    }

    private fun drawParticles(canvas: Canvas) {
        if (particles.isEmpty()) return
        val iterator = particles.iterator()
        while (iterator.hasNext()) {
            val item = iterator.next()
            item.x += item.vx
            item.y += item.vy
            item.vy += 0.22f
            item.life -= 0.045f
            if (item.life <= 0f) {
                iterator.remove()
            } else {
                p.color = item.color
                p.alpha = (255 * item.life).toInt().coerceIn(0, 255)
                canvas.drawCircle(item.x, item.y, cell * 0.055f, p)
            }
        }
        p.alpha = 255
        if (particles.isNotEmpty()) postInvalidateOnAnimation()
    }

    private fun checkGameOver() {
        if (gameOver || cell <= 0f) return
        val possible = tray.any { piece ->
            piece != null && !piece.used &&
                (0 until n).any { r -> (0 until n).any { c -> canPlace(piece.shape, r, c) } }
        }
        if (!possible) {
            gameOver = true
            post { onGameOver?.invoke() }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (gameOver || levelComplete) return true
        val slotWidth = width / 3f
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (event.y < trayTop) return false
                val index = (event.x / slotWidth).toInt().coerceIn(0, 2)
                val piece = tray[index] ?: return false
                if (piece.used) return false
                dragging = index
                fingerX = event.x
                fingerY = event.y
                parent?.requestDisallowInterceptTouchEvent(true)
                invalidate()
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
                    if (piece != null) {
                        val pos = targetPosition(piece)
                        if (pos != null && canPlace(piece.shape, pos.first, pos.second)) {
                            placePiece(piece, pos.first, pos.second)
                            piece.used = true
                            if (tray.all { it == null || it.used }) refillTray()
                            else checkGameOver()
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
}
