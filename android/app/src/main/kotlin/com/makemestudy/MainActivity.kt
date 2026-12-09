package com.makemestudy

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.makemestudy.core.designsystem.theme.MakeMeStudyTheme
import com.makemestudy.feature.home.HomeRoute
import dagger.hilt.android.AndroidEntryPoint

/** 画面が1つだけの構成（Single Activity）。画面の切り替えは Compose 側で行う。 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MakeMeStudyTheme {
                HomeRoute()
            }
        }
    }
}
