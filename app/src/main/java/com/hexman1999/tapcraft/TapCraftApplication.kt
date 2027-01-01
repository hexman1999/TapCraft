package com.hexman1999.tapcraft

import android.app.Application
import com.hexman1999.tapcraft.data.db.TapCraftDatabase
import com.hexman1999.tapcraft.data.prefs.PreferencesRepository
import com.hexman1999.tapcraft.data.repository.TapCraftRepository

class TapCraftApplication : Application() {
    val database: TapCraftDatabase by lazy { TapCraftDatabase.getInstance(this) }
    val repository: TapCraftRepository by lazy { TapCraftRepository(database.tapCraftDao()) }
    val preferencesRepository: PreferencesRepository by lazy { PreferencesRepository(this) }
}
