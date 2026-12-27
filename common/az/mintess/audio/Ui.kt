package az.mintess.audio

import android.app.Activity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import android.content.Context
import android.content.res.Configuration
import java.util.Locale
import kotlin.math.roundToInt

object Ui {
    private val tags=listOf("en","az","ru")
    private fun lang(c:Context)=c.getSharedPreferences("ui735",0).getString("language",null)
        ?.takeIf{it in tags} ?: c.resources.configuration.locales[0].language.takeIf{it in tags}?:"en"
    fun context(base:Context,car:Boolean=false):Context {
        val cfg=Configuration(base.resources.configuration)
        cfg.setLocale(Locale.forLanguageTag(lang(base)))
        if(car && cfg.screenWidthDp>=390 && cfg.screenHeightDp>=360){
            val scale=minOf(1.16f,cfg.screenWidthDp/360f,cfg.screenHeightDp/340f)
            cfg.densityDpi=(cfg.densityDpi*scale).roundToInt()
            cfg.screenWidthDp=(cfg.screenWidthDp/scale).roundToInt()
            cfg.screenHeightDp=(cfg.screenHeightDp/scale).roundToInt()
            cfg.smallestScreenWidthDp=(cfg.smallestScreenWidthDp/scale).roundToInt()
        }
        return base.createConfigurationContext(cfg)
    }
    fun label(c:Context)=listOf("English", "Azərbaycanca", "Русский")[tags.indexOf(lang(c))] + "  ▾"
    fun choose(activity:Activity){
        MaterialAlertDialogBuilder(activity).setSingleChoiceItems(arrayOf("English","Azərbaycanca","Русский"),tags.indexOf(lang(activity))){dlg,i->
            activity.getSharedPreferences("ui735",0).edit().putString("language",tags[i]).apply()
            dlg.dismiss()
            activity.recreate()
        }.show()
    }
}
