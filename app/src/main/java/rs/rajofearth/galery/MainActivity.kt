package rs.rajofearth.galery

import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.graphics.toArgb
import rs.rajofearth.galery.data.GaleryPreferences
import rs.rajofearth.galery.ui.GaleryApp
import rs.rajofearth.galery.ui.theme.GalleryTheme

internal fun Window.applyGalleryBackground(light: Boolean) {
    val background = (if (light) GalleryTheme.light else GalleryTheme.dark).background.toArgb()
    setBackgroundDrawable(ColorDrawable(background))
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val prefs = GaleryPreferences(applicationContext)
        val systemDark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES
        val light = prefs.appearance.usesLightPalette(systemDark)
        val transparent = android.graphics.Color.TRANSPARENT
        val bars = if (light) SystemBarStyle.light(transparent, 0x66000000) else SystemBarStyle.dark(transparent)
        enableEdgeToEdge(
            statusBarStyle = bars,
            navigationBarStyle = bars,
        )
        super.onCreate(savedInstanceState)
        window.applyGalleryBackground(light)
        setContent {
            GaleryApp(prefs)
        }
    }
}
