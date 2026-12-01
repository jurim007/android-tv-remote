package com.jurim007.androidtvremote.data.net

/**
 * Reads the small, flat XML documents TVs return (UPnP descriptions, Roku ECP replies). These
 * are simple enough to read without a parser, which also keeps them testable on the JVM.
 */
internal object SimpleXml {
    /** The text of the first `<name>` element, or null when it's missing or empty. */
    fun text(xml: String, name: String): String? =
        Regex("<${Regex.escape(name)}(?:\\s[^>]*)?>([^<]*)</${Regex.escape(name)}>")
            .find(xml)?.groupValues?.get(1)?.let(::decode)?.trim()?.takeIf(String::isNotEmpty)

    /** Every `<name attributes>text</name>` element, as its attributes and text. */
    fun elements(xml: String, name: String): List<Pair<Map<String, String>, String>> =
        Regex("<${Regex.escape(name)}((?:\\s[^>]*)?)>([^<]*)</${Regex.escape(name)}>")
            .findAll(xml)
            .map { match -> attributes(match.groupValues[1]) to decode(match.groupValues[2]).trim() }
            .toList()

    private fun attributes(source: String): Map<String, String> =
        Regex("""([\w:-]+)\s*=\s*"([^"]*)"""").findAll(source)
            .associate { it.groupValues[1] to decode(it.groupValues[2]) }

    fun decode(text: String): String = text
        .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
        .replace("&apos;", "'").replace("&#39;", "'").replace("&amp;", "&")
}
