package com.example.plotrelay

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.AndroidViewModel
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppLanguage(val tag: String, val label: String) {
    English("en", "English"),
    Spanish("es", "Español");

    val locale: Locale
        get() = Locale.forLanguageTag(tag)
}

data class LanguageState(val language: AppLanguage)

sealed interface LanguageEvent {
    data class Select(val language: AppLanguage) : LanguageEvent
}

object LanguageSettings {
    fun current(context: Context): AppLanguage {
        val saved =
            context
                .getSharedPreferences("PlotRelayLanguage", Context.MODE_PRIVATE)
                .getString("language", null)
        val tag = saved ?: context.resources.configuration.locales[0].language
        return AppLanguage.entries.firstOrNull { it.tag == tag } ?: AppLanguage.English
    }

    fun uiContext(base: Context, configuration: Configuration): Context =
        android.view.ContextThemeWrapper(base, base.theme).apply {
            applyOverrideConfiguration(configuration)
        }

    fun context(context: Context): Context {
        val configuration = Configuration(context.resources.configuration)
        configuration.setLocale(current(context).locale)
        return context.createConfigurationContext(configuration)
    }
}

class LanguageBloc(application: Application) : AndroidViewModel(application) {
    private val mutable = MutableStateFlow(LanguageState(LanguageSettings.current(application)))
    val state = mutable.asStateFlow()

    fun dispatch(event: LanguageEvent) {
        when (event) {
            is LanguageEvent.Select -> {
                if (event.language == mutable.value.language) return
                getApplication<Application>()
                    .getSharedPreferences("PlotRelayLanguage", Context.MODE_PRIVATE)
                    .edit()
                    .putString("language", event.language.tag)
                    .commit()
                mutable.value = LanguageState(event.language)
                WorkManager.getInstance(getApplication<Application>())
                    .enqueueUniqueWork(
                        "plotrelay_widget_language",
                        ExistingWorkPolicy.REPLACE,
                        OneTimeWorkRequestBuilder<PlotRelayPriceWorker>()
                            .setInputData(androidx.work.workDataOf("render_cached" to true))
                            .build(),
                    )
                PlotRelayPriceWorker.triggerWidgetRedraw(getApplication())
            }
        }
    }
}

val LocalLanguageBloc =
    staticCompositionLocalOf<LanguageBloc> { error("Language provider is missing") }
val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.English }
private val LocalLanguageResources = staticCompositionLocalOf<Resources?> { null }

@Composable
fun LanguageProvider(bloc: LanguageBloc, content: @Composable () -> Unit) {
    val state by bloc.state.collectAsState()
    val base = LocalContext.current
    val deviceConfiguration = LocalConfiguration.current
    val configuration =
        remember(deviceConfiguration, state.language) {
            Configuration(deviceConfiguration).apply { setLocale(state.language.locale) }
        }
    val localized =
        remember(base, configuration) { LanguageSettings.uiContext(base, configuration) }
    CompositionLocalProvider(
        LocalContext provides localized,
        LocalConfiguration provides configuration,
        LocalLanguageBloc provides bloc,
        LocalAppLanguage provides state.language,
        LocalLanguageResources provides localized.resources,
        content = content,
    )
}

@Composable
fun tr(id: Int, vararg args: Any): String {
    val resources = LocalLanguageResources.current ?: return if (args.isEmpty()) stringResource(id) else stringResource(id, *args)
    return if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
}

@Composable
fun plural(id: Int, count: Int): String =
    (LocalLanguageResources.current ?: LocalContext.current.resources)
        .getQuantityString(id, count, count)

object Intl {
    fun number(value: Number, locale: Locale): String =
        NumberFormat.getNumberInstance(locale).format(value)

    fun date(raw: String, locale: Locale): String? =
        runCatching {
                DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                    .withLocale(locale)
                    .withZone(ZoneId.systemDefault())
                    .format(Instant.parse(raw))
            }
            .getOrNull()

    fun text(context: Context, id: Int, vararg args: Any): String =
        LanguageSettings.context(context).getString(id, *args)
}

@Composable
fun LanguagePicker(
    compact: Boolean = false,
    contentColor: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.White,
) {
    val bloc = LocalLanguageBloc.current
    val state by bloc.state.collectAsState()
    var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    if (compact) {
        androidx.compose.foundation.layout.Box {
            androidx.compose.material3.TextButton(onClick = { open = true }) {
                androidx.compose.material3.Text(
                    state.language.tag.uppercase(Locale.ROOT),
                    color = contentColor,
                )
            }
            androidx.compose.material3.DropdownMenu(
                expanded = open,
                onDismissRequest = { open = false },
            ) {
                AppLanguage.entries.forEach { language ->
                    androidx.compose.material3.DropdownMenuItem(
                        text = { androidx.compose.material3.Text(language.label) },
                        onClick = {
                            bloc.dispatch(LanguageEvent.Select(language))
                            open = false
                        },
                    )
                }
            }
        }
    } else {
        androidx.compose.foundation.layout.Column {
            androidx.compose.material3.Text(tr(R.string.language))
            androidx.compose.foundation.layout.Row(
                horizontalArrangement =
                    androidx.compose.foundation.layout.Arrangement.spacedBy(
                        androidx.compose.ui.unit.Dp(12f)
                    )
            ) {
                AppLanguage.entries.forEach { language ->
                    androidx.compose.material3.FilterChip(
                        selected = state.language == language,
                        onClick = { bloc.dispatch(LanguageEvent.Select(language)) },
                        label = { androidx.compose.material3.Text(language.label) },
                    )
                }
            }
        }
    }
}
