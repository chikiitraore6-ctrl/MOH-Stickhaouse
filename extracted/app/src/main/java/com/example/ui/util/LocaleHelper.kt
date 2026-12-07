package com.example.ui.util

import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import com.example.data.preferences.AppLanguage
import java.util.Locale

class LocalizedContextWrapper(
    base: Context,
    private val localizedResources: Resources,
) : ContextWrapper(base) {
    override fun getResources(): Resources = localizedResources
    override fun getAssets(): AssetManager = localizedResources.assets
}

object LocaleHelper {
    fun localizedContext(base: Context, language: AppLanguage): Context {
        val locale = when (language) {
            AppLanguage.SYSTEM -> {
                val sys = base.resources.configuration.locales[0]
                if (sys.language == "fr") Locale.FRENCH else Locale.ENGLISH
            }
            AppLanguage.FR -> Locale.FRENCH
            AppLanguage.EN -> Locale.ENGLISH
        }
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        val configCtx = base.createConfigurationContext(config)
        return LocalizedContextWrapper(base, configCtx.resources)
    }
}
