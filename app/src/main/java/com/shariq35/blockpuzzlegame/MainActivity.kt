package com.shariq35.blockpuzzlegame

import android.content.Context
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var scoreText: TextView
    private lateinit var bestScoreText: TextView
    private lateinit var gameView: BlockGameView
    private var bestScore = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        scoreText = findViewById(R.id.scoreText)
        bestScoreText = findViewById(R.id.bestScoreText)
        gameView = findViewById(R.id.blockGameView)
        val restartButton: Button = findViewById(R.id.restartButton)

        val prefs = getSharedPreferences("BlockPuzzlePrefs", Context.MODE_PRIVATE)
        bestScore = prefs.getInt("best_score", 0)
        bestScoreText.text = bestScore.toString()

        gameView.onScoreChanged = { newScore ->
            scoreText.text = newScore.toString()
            if (newScore > bestScore) {
                bestScore = newScore
                bestScoreText.text = bestScore.toString()
                prefs.edit().putInt("best_score", bestScore).apply()
            }
        }

        gameView.onGameOver = {
            AlertDialog.Builder(this)
                .setTitle("Game Over!")
                .setMessage("Aapka Score: ${scoreText.text}\nBest Score: $bestScore")
                .setCancelable(false)
                .setPositiveButton("Phir Se Khelein") { _, _ ->
                    gameView.resetGame()
                }
                .show()
        }

        restartButton.setOnClickListener {
            gameView.resetGame()
        }
    }
}
