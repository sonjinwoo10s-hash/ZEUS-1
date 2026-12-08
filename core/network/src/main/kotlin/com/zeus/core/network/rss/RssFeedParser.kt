package com.zeus.core.network.rss

import java.io.StringReader
import javax.inject.Inject
import javax.inject.Singleton
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

data class RssFeedEntry(
    val title: String,
    val link: String,
    val publishedText: String? = null,
)

@Singleton
class RssFeedParser @Inject constructor() {

    fun parse(xmlContent: String): List<RssFeedEntry> {
        if (xmlContent.isBlank()) return emptyList()
        val entries = mutableListOf<RssFeedEntry>()
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xmlContent))

        var event = parser.eventType
        var insideItem = false
        var title = ""
        var link = ""
        var enclosureUrl = ""
        var pubDate: String? = null

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name.lowercase()
                    when (tag) {
                        "item", "entry" -> {
                            insideItem = true
                            title = ""
                            link = ""
                            enclosureUrl = ""
                            pubDate = null
                        }

                        "title" -> if (insideItem) title = parser.nextText().trim()
                        "pubdate", "updated", "published" -> if (insideItem) {
                            pubDate = parser.nextText().trim()
                        }

                        "enclosure" -> if (insideItem) {
                            val url = parser.getAttributeValue(null, "url").orEmpty().trim()
                            if (url.isNotBlank()) enclosureUrl = url
                        }

                        "link" -> if (insideItem) {
                            val href = parser.getAttributeValue(null, "href").orEmpty().trim()
                            link = if (href.isNotBlank()) href else parser.nextText().trim()
                        }
                    }
                }

                XmlPullParser.END_TAG -> {
                    val tag = parser.name.lowercase()
                    if ((tag == "item" || tag == "entry") && insideItem) {
                        insideItem = false
                        val resolvedUrl = when {
                            enclosureUrl.startsWith("magnet:", ignoreCase = true) -> enclosureUrl
                            link.startsWith("magnet:", ignoreCase = true) -> link
                            enclosureUrl.isNotBlank() -> enclosureUrl
                            else -> link
                        }
                        if (title.isNotBlank() && resolvedUrl.isNotBlank()) {
                            entries += RssFeedEntry(title, resolvedUrl, pubDate)
                        }
                    }
                }
            }
            event = parser.next()
        }
        return entries
    }
}
