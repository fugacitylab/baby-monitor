package com.babymonitor.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.babymonitor.app.model.AppRole
import com.babymonitor.app.ui.screens.BabyUnitScreen
import com.babymonitor.app.ui.screens.HomeScreen
import com.babymonitor.app.ui.screens.ParentUnitScreen
import com.babymonitor.app.ui.theme.BabyMonitorTheme
import com.babymonitor.app.ui.theme.MidnightBg

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            BabyMonitorTheme {
                var currentRole by rememberSaveable { mutableStateOf(AppRole.HOME) }

                BackHandler(enabled = currentRole != AppRole.HOME) {
                    currentRole = AppRole.HOME
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MidnightBg
                ) {
                    when (currentRole) {
                        AppRole.HOME -> HomeScreen(
                            onSelectBabyUnit = { currentRole = AppRole.BABY_UNIT },
                            onSelectParentUnit = { currentRole = AppRole.PARENT_UNIT }
                        )
                        AppRole.BABY_UNIT -> BabyUnitScreen(
                            onBack = { currentRole = AppRole.HOME }
                        )
                        AppRole.PARENT_UNIT -> ParentUnitScreen(
                            onBack = { currentRole = AppRole.HOME }
                        )
                    }
                }
            }
        }
    }
}
