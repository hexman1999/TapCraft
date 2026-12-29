package com.example

import android.app.Application
import com.example.data.db.TapCraftDatabase
import com.example.data.prefs.PreferencesRepository
import com.example.data.repository.TapCraftRepository

class TapCraftApplication : Application() {
    val database: TapCraftDatabase by lazy { TapCraftDatabase.getInstance(this) }
    val repository: TapCraftRepository by lazy { TapCraftRepository(database.tapCraftDao()) }
    val preferencesRepository: PreferencesRepository by lazy { PreferencesRepository(this) }
}
