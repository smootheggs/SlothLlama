package app.localmind.assistant.data.edition

import android.content.Context
import android.util.Log
import app.localmind.assistant.domain.edition.Ratings
import app.localmind.assistant.domain.edition.Spectrum
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * (2.14) The built-in ratings for the spectrum: AllSides Media Bias Ratings as they stood in
 * October 2019 (CC BY-NC 4.0, AllSides.com), news outlets only, shipped as a file in the app
 * (assets/spectrum). A starting point: a ratings file you open, and your own choices, go over it.
 */
@Singleton
class SpectrumBook @Inject constructor(@ApplicationContext private val context: Context) {

    val builtIn: Spectrum.Book by lazy { Spectrum.Book(load()) }

    private fun load(): Ratings? = runCatching {
        val text = context.assets.open(ASSET).use { it.readBytes().toString(Charsets.UTF_8) }
        Spectrum.parseFile(text, "AllSides 2019")
    }.onFailure { Log.w("SpectrumBook", "Couldn't read the built-in ratings", it) }.getOrNull()

    companion object {
        const val ASSET = "spectrum/allsides-2019-10.csv"
    }
}
