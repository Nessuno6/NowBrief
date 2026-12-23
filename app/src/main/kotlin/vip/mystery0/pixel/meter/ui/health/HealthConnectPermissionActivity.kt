package vip.mystery0.pixel.meter.ui.health

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kakao.taxi.oneui.OneUi
import com.kakao.taxi.oneui.OneUiCapsuleButton
import com.kakao.taxi.oneui.OneUiCardGroup
import com.kakao.taxi.oneui.OneUiTheme

class HealthConnectPermissionActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent {
            OneUiTheme(darkTheme = isSystemInDarkTheme()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(OneUi.colors.background)
                        .padding(20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    OneUiCardGroup(Modifier.widthIn(max = 520.dp)) {
                        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text("Health Connect privacy", style = OneUi.type.sectionHeader, color = OneUi.colors.onSurface)
                            Text(
                                "NowBrief reads steps, sleep, heart rate, active calories, distance, and blood oxygen solely to display your daily vitals on-device. No health data is uploaded or sent to any cloud server.",
                                style = OneUi.type.body,
                                color = OneUi.colors.onSurfaceVariant,
                            )
                            OneUiCapsuleButton("Got it", emphasized = true, modifier = Modifier.fillMaxWidth()) {
                                finish()
                            }
                        }
                    }
                }
            }
        }
    }
}
