package com.rubills.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.rubills.app.ui.AppViewModel
import com.rubills.app.ui.RubillsApp
import com.rubills.app.ui.RubillsTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RubillsTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    RubillsApp(vm)
                }
            }
        }
    }
}
