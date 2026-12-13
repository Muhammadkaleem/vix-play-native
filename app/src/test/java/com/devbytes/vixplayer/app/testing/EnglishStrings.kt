package com.devbytes.vixplayer.app.testing

import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.ui.common.AppText
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/**
 * Serves the app's real English `values/strings.xml` to [AppText] in JVM unit tests, so code that
 * builds labels from resources can be tested — and the tests check the actual wording.
 * Call [install] from a test's `@Before` (or init block).
 */
object EnglishStrings {
    private val strings = mutableMapOf<String, String>()
    private val plurals = mutableMapOf<String, Map<String, String>>()

    private val loaded by lazy {
        val file = listOf("src/main/res/values/strings.xml", "app/src/main/res/values/strings.xml")
            .map(::File).first { it.exists() }
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val root = doc.documentElement
        root.getElementsByTagName("string").let { list ->
            for (i in 0 until list.length) {
                val e = list.item(i) as Element
                strings[e.getAttribute("name")] = unescape(e.textContent)
            }
        }
        root.getElementsByTagName("plurals").let { list ->
            for (i in 0 until list.length) {
                val e = list.item(i) as Element
                val items = e.getElementsByTagName("item")
                plurals[e.getAttribute("name")] = (0 until items.length).associate {
                    val item = items.item(it) as Element
                    item.getAttribute("quantity") to unescape(item.textContent)
                }
            }
        }
        true
    }

    private fun nameOf(id: Int, type: Class<*>): String =
        type.fields.first { it.getInt(null) == id }.name

    fun install() {
        check(loaded)
        AppText.install(object : AppText.Resolver {
            override fun string(id: Int, args: Array<out Any>): String {
                val text = strings.getValue(nameOf(id, R.string::class.java))
                return if (args.isEmpty()) text else String.format(java.util.Locale.US, text, *args)
            }

            override fun plural(id: Int, count: Int, args: Array<out Any>): String {
                val forms = plurals.getValue(nameOf(id, R.plurals::class.java))
                val text = (if (count == 1) forms["one"] else null) ?: forms.getValue("other")
                return String.format(java.util.Locale.US, text, *args)
            }
        })
    }

    private fun unescape(s: String): String =
        s.replace("\\'", "'").replace("\\\"", "\"").replace("\\n", "\n").replace("\\@", "@").replace("\\?", "?")
}
