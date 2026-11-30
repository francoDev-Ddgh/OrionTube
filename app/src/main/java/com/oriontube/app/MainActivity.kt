package com.oriontube.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.oriontube.app.ui.theme.OrionTubeTheme
import com.oriontube.app.data.stream.NewPipeSource

class MainActivity : ComponentActivity() {
    override fun onResume() {
        super.onResume()
        NewPipeSource.updateLocalization()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            OrionTubeTheme {
                OrionTubeApp()
            }
        }
    }
}
