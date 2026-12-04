package com.example.plotrelay

import android.app.Application
import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LanguageBlocTest {
    private val application =
        InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application

    @Test
    fun localizedUiContextPreservesActivityResultOwner() {
        androidx.test.core.app.ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val configuration =
                    android.content.res.Configuration(activity.resources.configuration).apply {
                        setLocale(AppLanguage.Spanish.locale)
                    }
                val localized = LanguageSettings.uiContext(activity, configuration)
                assertEquals("Crear panel", localized.getString(R.string.create_panel))
                var owner: Context = localized
                while (
                    owner is android.content.ContextWrapper &&
                        owner !is androidx.activity.result.ActivityResultRegistryOwner
                ) owner = owner.baseContext
                assertSame(
                    "The translated context must retain the activity used by file and voice launchers",
                    activity,
                    owner,
                )
            }
        }
    }

    @Test
    fun languageUpdatesResourcesAndSurvivesProviderRecreation() {
        withRestoredLanguage {
            val bloc = LanguageBloc(application)
            bloc.dispatch(LanguageEvent.Select(AppLanguage.Spanish))
            assertEquals(AppLanguage.Spanish, bloc.state.value.language)
            assertEquals(
                "Crear panel",
                LanguageSettings.context(application).getString(R.string.create_panel),
            )
            assertEquals(AppLanguage.Spanish, LanguageBloc(application).state.value.language)
            bloc.dispatch(LanguageEvent.Select(AppLanguage.English))
            assertEquals(
                "Create panel",
                LanguageSettings.context(application).getString(R.string.create_panel),
            )
            assertEquals(AppLanguage.English, LanguageBloc(application).state.value.language)
        }
    }

    @Test
    fun chartsAndIntlUseTheSelectedLocale() = runBlocking {
        withRestoredLanguage {
            val bloc = LanguageBloc(application)
            val repository = PanelRepository(application).apply { preview = true }
            bloc.dispatch(LanguageEvent.Select(AppLanguage.English))
            val english =
                runBlocking { repository.render(PanelRepository.starter(), single = true) }!!
            bloc.dispatch(LanguageEvent.Select(AppLanguage.Spanish))
            val spanish =
                runBlocking { repository.render(PanelRepository.starter(), single = true) }!!
            assertEquals(english.width, spanish.width)
            assertEquals(english.height, spanish.height)
            assertFalse(
                "Changing language must rerender chart labels and decimal separators",
                english.sameAs(spanish),
            )
            assertTrue(Intl.number(1234.5, AppLanguage.Spanish.locale).contains(",5"))
            assertTrue(Intl.number(1234.5, AppLanguage.English.locale).contains(".5"))
            val instant = "2026-12-04T12:00:00Z"
            assertNotEquals(
                Intl.date(instant, AppLanguage.English.locale),
                Intl.date(instant, AppLanguage.Spanish.locale),
            )
            english.recycle()
            spanish.recycle()
        }
    }

    private fun withRestoredLanguage(block: () -> Unit) {
        val prefs = application.getSharedPreferences("PlotRelayLanguage", Context.MODE_PRIVATE)
        val original = prefs.getString("language", null)
        val originalLanguage = LanguageSettings.current(application)
        try {
            block()
        } finally {
            LanguageBloc(application).dispatch(LanguageEvent.Select(originalLanguage))
            if (original == null) prefs.edit().remove("language").commit()
        }
    }
}
