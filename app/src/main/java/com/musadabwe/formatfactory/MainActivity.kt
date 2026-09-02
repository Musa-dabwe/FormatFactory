package com.musadabwe.formatfactory

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.musadabwe.formatfactory.ui.components.FfScreenTitle
import com.musadabwe.formatfactory.ui.theme.FfBackground
import com.musadabwe.formatfactory.ui.theme.FormatFactoryTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FormatFactoryTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(FfBackground),
                    contentAlignment = Alignment.Center
                ) {
                    FfScreenTitle("Format Factory")
                }
            }
        }
    }
}