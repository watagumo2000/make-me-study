package com.makemestudy

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

/** Hilt の起点。アプリ全体で共有するオブジェクト（DB など）はここを根に作られる。 */
@HiltAndroidApp
class MakeMeStudyApplication : Application()
