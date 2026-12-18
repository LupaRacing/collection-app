package com.collection.app

import android.os.Bundle
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.collection.app.ui.AppTheme
import com.collection.app.ui.MainScreen
import com.collection.app.ui.SetupScreen
import com.collection.app.ui.UpdateDialog

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Icônes claires dans les barres système : l'appli est toujours sombre.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            AppTheme {
                val vm: AppViewModel = viewModel()
                if (vm.code == null) SetupScreen(vm) else MainScreen(vm)
                UpdateDialog()
            }
        }
    }
}
