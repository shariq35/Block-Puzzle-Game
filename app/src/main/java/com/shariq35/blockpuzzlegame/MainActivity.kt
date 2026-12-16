package com.shariq35.blockpuzzlegame

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.os.Bundle
import android.widget.Button
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var scoreText: TextView
    private lateinit var bestScoreText: TextView
    private lateinit var levelText: TextView
    private lateinit var gameView: BlockGameView

    private lateinit var rotateButton: Button
    private lateinit var bombButton: Button

    private var bestScore = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        scoreText = findViewById(R.id.scoreText)
        bestScoreText = findViewById(R.id.bestScoreText)
        levelText = findViewById(R.id.levelText)
        gameView = findViewById(R.id.blockGameView)

        val restartButton: Button = findViewById(R.id.restartButton)
        rotateButton = findViewById(R.id.rotateButton)
        bombButton = findViewById(R.id.bombButton)

        val prefs = getSharedPreferences("BlockPuzzlePrefs", Context.MODE_PRIVATE)
        bestScore = prefs.getInt("best_score", 0)

        bestScoreText.text = "Best: $bestScore"

        gameView.onScoreChanged = { newScore ->
            scoreText.text = "Score: $newScore"

            if (newScore > bestScore) {
                bestScore = newScore
                bestScoreText.text = "Best: $bestScore"
                prefs.edit().putInt("best_score", bestScore).apply()
            }
        }

        gameView.onLevelChanged = { newLevel ->
            levelText.text = "Level: $newLevel"
        }

        gameView.onPowerUpsChanged = { rotates, bombs, bombActive ->
            rotateButton.text = "🔄 Rotate ($rotates)"
            rotateButton.isEnabled = rotates > 0

            bombButton.text = if (bombActive) {
                "✖ Cancel Bomb"
            } else {
                "💣 Bomb ($bombs)"
            }
            bombButton.isEnabled = bombs > 0 || bombActive
        }

        gameView.onGameOver = {
            AlertDialog.Builder(this)
                .setTitle("Game Over!")
                .setMessage("Score: ${gameView.currentScore}\nBest Score: $bestScore")
                .setCancelable(false)
                .setPositiveButton("Play Again") { _, _ ->
                    gameView.resetGame()
                }
                .show()
        }

        gameView.onLevelComplete = { completedLevel ->
            AlertDialog.Builder(this)
                .setTitle("Level $completedLevel Complete!")
                .setMessage("Great work! Ready for the next level?")
                .setCancelable(false)
                .setPositiveButton("Continue") { _, _ ->
                    gameView.nextLevel()
                }
                .show()
        }

        rotateButton.setOnClickListener {
            gameView.rotateTrayPieces()
        }

        bombButton.setOnClickListener {
            gameView.toggleBombMode()
        }

        restartButton.setOnClickListener {
            gameView.resetGame()
        }

        // Listeners set hone ke baad game ko initialize karein.
        gameView.resetGame()
    }
}
