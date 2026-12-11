package com.petertv.app

object M3uParser {
    private val attrRegex = Regex("""([\w-]+)="([^"]*)"""")
    const val NO_GROUP = "Sin categoría"

    fun parse(text: String): List<Channel> = parse(text.lineSequence())

    /** Lee línea por línea (sirve para listas enormes sin cargar todo el texto). */
    fun parse(lines: Sequence<String>): List<Channel> {
        val out = ArrayList<Channel>()
        val groups = HashMap<String, String>() // reutiliza el mismo texto de categoría
        var name: String? = null
        var logo: String? = null
        var group: String? = null
        var extGrp: String? = null
        var ua: String? = null
        var ref: String? = null

        for (raw in lines) {
            val line = raw.trim().removePrefix("\uFEFF")
            when {
                line.isEmpty() -> Unit
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    val attrs = HashMap<String, String>()
                    for (m in attrRegex.findAll(line)) {
                        attrs[m.groupValues[1].lowercase()] = m.groupValues[2]
                    }
                    logo = attrs["tvg-logo"]?.takeIf { it.isNotBlank() }
                    group = attrs["group-title"]?.takeIf { it.isNotBlank() }
                    name = titleOf(line) ?: attrs["tvg-name"]
                }
                line.startsWith("#EXTGRP:", ignoreCase = true) -> {
                    extGrp = line.substring(8).trim().takeIf { it.isNotEmpty() }
                }
                line.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                    val opt = line.substring(11).trim()
                    val key = opt.substringBefore('=').lowercase()
                    val value = opt.substringAfter('=', "")
                    when (key) {
                        "http-user-agent" -> ua = value
                        "http-referrer", "http-referer" -> ref = value
                    }
                }
                line.startsWith("#") -> Unit
                else -> {
                    var url = line
                    var chUa = ua
                    var chRef = ref
                    // Formato estilo Kodi: url|User-Agent=xxx&Referer=yyy
                    if (url.contains('|')) {
                        val headers = url.substringAfter('|')
                        url = url.substringBefore('|')
                        for (kv in headers.split('&')) {
                            val k = kv.substringBefore('=').trim().lowercase()
                            val v = kv.substringAfter('=', "").trim()
                            when (k) {
                                "user-agent" -> chUa = v
                                "referer", "referrer" -> chRef = v
                            }
                        }
                    }
                    if (url.contains("://")) {
                        val title = name?.takeIf { it.isNotBlank() } ?: url.substringAfterLast('/')
                        val g = group ?: extGrp ?: NO_GROUP
                        out.add(Channel(title, url, logo, groups.getOrPut(g) { g }, chUa, chRef))
                    }
                    name = null; logo = null; group = null; extGrp = null; ua = null; ref = null
                }
            }
        }
        return out
    }

    /** Cuenta canales sin crear objetos (para validar listas grandes). */
    fun count(lines: Sequence<String>): Int {
        var n = 0
        for (raw in lines) {
            val l = raw.trim()
            if (l.isNotEmpty() && !l.startsWith("#") && l.contains("://")) n++
        }
        return n
    }

    /** El nombre del canal es lo que va después de la primera coma fuera de comillas. */
    private fun titleOf(line: String): String? {
        var inQuotes = false
        for (i in line.indices) {
            val c = line[i]
            if (c == '"') inQuotes = !inQuotes
            else if (c == ',' && !inQuotes) {
                return line.substring(i + 1).trim().takeIf { it.isNotEmpty() }
            }
        }
        return null
    }
}
