package com.yourname.app.ui

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.yourname.app.databinding.ActivityMainBinding
import com.yourname.app.R
import com.yourname.app.data.archive.ArchiveSource
import com.yourname.app.data.archive.ArchiveSourceMatch
import com.yourname.app.ui.archive.ArchiveCatalogActivity
import com.yourname.app.player.ExoPlayerManager
import com.yourname.app.scraper.ContentScraper
import com.yourname.app.scraper.StreamResolver
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private lateinit var playerManager: ExoPlayerManager
    private val scraper = ContentScraper()
    private lateinit var streamResolver: StreamResolver
    private var sourceRequestGeneration = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        playerManager = ExoPlayerManager(this)
        binding.playerView.player = playerManager.player
        streamResolver = StreamResolver(this)
        val sourcePreferences = getSharedPreferences("archive_source", MODE_PRIVATE)
        if (savedInstanceState == null) {
            sourcePreferences.getString("last_source", null)?.let { binding.etUrlInput.setText(it) }
        }

        binding.btnStartStreaming.setOnClickListener {
            val generation = ++sourceRequestGeneration
            val targetUrl = binding.etUrlInput.text.toString().trim()
            binding.progressBar.visibility = View.GONE
            if (targetUrl.isNotEmpty()) {
                when (ArchiveSource.classify(targetUrl)) {
                    ArchiveSourceMatch.SUPPORTED -> {
                        sourcePreferences.edit().putString("last_source", ArchiveSource.CANONICAL_URL).apply()
                        playerManager.player?.pause()
                        binding.tvStatus.setText(R.string.archive_source_opened)
                        startActivity(ArchiveCatalogActivity.intent(this))
                    }
                    ArchiveSourceMatch.INVALID_ARCHIVE -> {
                        binding.tvStatus.setText(R.string.archive_invalid_source)
                        Toast.makeText(this, R.string.archive_invalid_source, Toast.LENGTH_LONG).show()
                    }
                    ArchiveSourceMatch.OTHER -> startEndToEndFlow(targetUrl, generation)
                }
            } else {
                Toast.makeText(this, "Lütfen geçerli bir film/dizi URL'si girin", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnPlayPause.setOnClickListener {
            playerManager.player?.let { player ->
                if (player.isPlaying) player.pause() else player.play()
            }
        }

        binding.btnForward.setOnClickListener {
            playerManager.player?.let { player ->
                player.seekTo(player.currentPosition + 10000)
            }
        }

        binding.btnRewind.setOnClickListener {
            playerManager.player?.let { player ->
                player.seekTo(player.currentPosition - 10000)
            }
        }
    }

    private fun startEndToEndFlow(pageUrl: String, generation: Int) {
        binding.progressBar.visibility = View.VISIBLE
        binding.tvStatus.text = "Kaynak taranıyor..."

        lifecycleScope.launch {
            val scrapedContent = scraper.scrapeMoviePage(pageUrl)
            if (generation != sourceRequestGeneration) return@launch

            if (scrapedContent != null && scrapedContent.embedUrl.isNotEmpty()) {
                runOnUiThread { binding.tvStatus.text = "Video çözümleniyor..." }

                streamResolver.resolve(scrapedContent.embedUrl, object : StreamResolver.StreamCallback {
                    override fun onStreamResolved(m3u8Url: String) {
                        runOnUiThread {
                            if (generation != sourceRequestGeneration || isFinishing || isDestroyed) return@runOnUiThread
                            binding.progressBar.visibility = View.GONE
                            binding.tvStatus.text = scrapedContent.title
                            playerManager.playUrl(m3u8Url)
                            Toast.makeText(this@MainActivity, "Oynatılıyor", Toast.LENGTH_SHORT).show()
                        }
                    }

                    override fun onError(message: String) {
                        runOnUiThread {
                            if (generation != sourceRequestGeneration || isFinishing || isDestroyed) return@runOnUiThread
                            binding.progressBar.visibility = View.GONE
                            binding.tvStatus.text = "Hata oluştu"
                            Toast.makeText(this@MainActivity, "Çözümleme Hatası: $message", Toast.LENGTH_LONG).show()
                        }
                    }
                })
            } else {
                runOnUiThread {
                    binding.progressBar.visibility = View.GONE
                    binding.tvStatus.text = "Video kaynağı bulunamadı"
                    Toast.makeText(this@MainActivity, "Sayfadan video bilgisi çekilemedi.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    override fun onDestroy() {
        sourceRequestGeneration++
        super.onDestroy()
        playerManager.release()
    }
}
