package com.example.ui

import android.content.Context
import com.example.ai.GeminiHindiTranslator
import com.example.audio.HindiDubbingEngine
import com.example.data.DubbingDatabase
import com.example.data.DubbingRepository

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val database: DubbingDatabase by lazy { DubbingDatabase.getInstance(appContext) }
    val repository: DubbingRepository by lazy { DubbingRepository(appContext, database.dubbingDao()) }
    val translator: GeminiHindiTranslator by lazy { GeminiHindiTranslator() }
    val dubbingEngine: HindiDubbingEngine by lazy { HindiDubbingEngine(appContext) }
}
