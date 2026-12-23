package com.kakao.taxi

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity

/**
 * Deep-link entry point triggered by tapping the Samsung Now Bar live pill
 * or `com.kakao.taxi.OPEN_BRIEF`. Routes seamlessly into the unified One UI 9 [MainActivity].
 */
class NowBriefActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val launch = Intent(this, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_INITIAL_TAB, 0)
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        startActivity(launch)
        finish()
    }
}
