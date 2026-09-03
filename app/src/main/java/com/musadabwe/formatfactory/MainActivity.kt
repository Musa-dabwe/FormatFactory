package com.musadabwe.formatfactory

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.musadabwe.formatfactory.ui.navigation.FormatFactoryApp
import com.musadabwe.formatfactory.ui.theme.FormatFactoryTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FormatFactoryTheme {
                FormatFactoryApp()
            }
        }
    }
}