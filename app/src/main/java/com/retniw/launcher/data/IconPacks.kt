package com.retniw.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.drawable.Drawable
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream

/** A loaded icon pack: its resources plus the appfilter.xml component → drawable map. */
class IconPack(
    val packageName: String,
    private val res: Resources,
    private val byComponent: Map<String, String>,
    private val byPackage: Map<String, String>,
) {
    private val ids = HashMap<String, Int>()

    fun drawableFor(component: ComponentName, densityDpi: Int): Drawable? {
        val name = byComponent[component.flattenToString()] ?: byPackage[component.packageName] ?: return null
        val id = synchronized(ids) { ids.getOrPut(name) { res.getIdentifier(name, "drawable", packageName) } }
        if (id == 0) return null
        return runCatching { res.getDrawableForDensity(id, densityDpi, null) }.getOrNull()
    }
}

/** Finds and parses icon packs made for Nova/ADW/Apex/Go-style launchers (the common format). */
object IconPacks {
    private val ACTIONS = listOf(
        "org.adw.launcher.THEMES",
        "com.novalauncher.THEME",
        "com.teslacoilsw.launcher.THEME",
        "com.anddoes.launcher.THEME",
        "com.gau.go.launcherex.theme",
    )

    data class Info(val packageName: String, val label: String)

    fun installed(context: Context): List<Info> {
        val pm = context.packageManager
        return ACTIONS
            .flatMap { action -> runCatching { pm.queryIntentActivities(Intent(action), 0) }.getOrDefault(emptyList()) }
            .distinctBy { it.activityInfo.packageName }
            .map { Info(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
            .sortedBy { it.label.lowercase() }
    }

    fun load(context: Context, packageName: String): IconPack? = runCatching {
        val res = context.packageManager.getResourcesForApplication(packageName)
        val byComponent = HashMap<String, String>()
        val byPackage = HashMap<String, String>()

        val xmlId = res.getIdentifier("appfilter", "xml", packageName)
        val parser: XmlPullParser = if (xmlId != 0) {
            res.getXml(xmlId)
        } else {
            val bytes = res.assets.open("appfilter.xml").use { it.readBytes() }
            XmlPullParserFactory.newInstance().newPullParser().apply {
                setInput(ByteArrayInputStream(bytes), "UTF-8")
            }
        }

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "item") {
                val comp = parser.getAttributeValue(null, "component")
                val drawable = parser.getAttributeValue(null, "drawable")
                if (comp != null && !drawable.isNullOrEmpty()) {
                    parseComponent(comp)?.let { cn ->
                        byComponent.putIfAbsent(cn.flattenToString(), drawable)
                        byPackage.putIfAbsent(cn.packageName, drawable)
                    }
                }
            }
            event = parser.next()
        }
        IconPack(packageName, res, byComponent, byPackage)
    }.getOrNull()

    /** "ComponentInfo{com.app/com.app.Main}" or "{com.app/.Main}" → ComponentName. */
    private fun parseComponent(raw: String): ComponentName? {
        val inner = raw.substringAfter('{', "").substringBefore('}')
        val slash = inner.indexOf('/')
        if (slash <= 0 || slash == inner.lastIndex) return null
        val pkg = inner.substring(0, slash)
        var cls = inner.substring(slash + 1)
        if (cls.startsWith('.')) cls = pkg + cls
        return ComponentName(pkg, cls)
    }
}
