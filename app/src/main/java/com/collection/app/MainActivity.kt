package com.collection.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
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
        AddNotifications.schedule(this)
        if (Build.VERSION.SDK_INT >= 33 && savedInstanceState == null &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            // Android 13+ : sans cette autorisation, aucun ajout du groupe ne peut être notifié.
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        setContent {
            AppTheme {
                val vm: AppViewModel = viewModel()
                if (vm.code == null) SetupScreen(vm) else MainScreen(vm)
                UpdateDialog()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        AddNotifications.appVisible = true
    }

    override fun onStop() {
        super.onStop()
        AddNotifications.appVisible = false
    }
}
