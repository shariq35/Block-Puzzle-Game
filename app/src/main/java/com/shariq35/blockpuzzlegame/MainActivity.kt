package com.shariq35.blockpuzzlegame

import android.content.Context
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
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
        bestScoreText.text = "Best: $bestScore"

        gameView.onScoreChanged = { newScore ->
            scoreText.text = "Score: $newScore"
            if (newScore > bestScore) {
                bestScore = newScore
                bestScoreText.text = "Best: $bestScore"
                prefs.edit().putInt("best_score", bestScore).apply()
            }
        }

        gameView.onLevelCompleted = {
            Toast.makeText(this, "Level Complete! 🎉 +Bonus", Toast.LENGTH_SHORT).show()
        }

        gameView.onGameOver = {
            AlertDialog.Builder(this)
                .setTitle("Game Over!")
                .setMessage("${scoreText.text}\nBest Score: $bestScore")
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
