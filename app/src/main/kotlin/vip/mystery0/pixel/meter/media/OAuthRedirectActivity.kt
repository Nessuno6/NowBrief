package com.kakao.taxi.media

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.kakao.taxi.MainActivity
import com.kakao.taxi.data.repository.NowBriefRepository
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

/**
 * Receives OAuth 2.0 PKCE redirects for Spotify (`nowbrief://callback/spotify`)
 * and YouTube (`com.kakao.taxi:/oauth2redirect`), completes token exchange, triggers
 * an immediate brief refresh, and returns smoothly to the Connected Media screen.
 */
class OAuthRedirectActivity : ComponentActivity() {
    private val mediaAccountsManager: MediaAccountsManager by inject()
    private val briefRepository: NowBriefRepository by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val callbackUri = intent?.data
        if (callbackUri == null) {
            finish()
            return
        }
        lifecycleScope.launch {
            val result = mediaAccountsManager.handleOAuthRedirect(callbackUri)
            val message = result.getOrElse { it.message ?: "Sign-in failed" }
            Toast.makeText(this@OAuthRedirectActivity, message, Toast.LENGTH_LONG).show()
            if (result.isSuccess) {
                launch { briefRepository.refreshAll() }
            }
            val openIntent = Intent(this@OAuthRedirectActivity, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MainActivity.EXTRA_INITIAL_TAB, 6)
            }
            startActivity(openIntent)
            finish()
        }
    }
}
