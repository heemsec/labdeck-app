package dev.heems.labdeck.ui.brand

/**
 * Family copy that is easy to change in one place.
 * An empty [TAGLINE] is not shown, and the header does not keep a gap for it.
 */
object Brand {
    const val TAGLINE = "Your homelab, at a glance."

    /** Used only on the privacy and terms pages. */
    const val SUPPORT_EMAIL = "heems.sec@gmail.com"
}

fun showsTagline(line: String): Boolean = line.isNotBlank()
