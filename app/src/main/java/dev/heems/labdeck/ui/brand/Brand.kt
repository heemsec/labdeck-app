package dev.heems.labdeck.ui.brand

/**
 * Family copy that is easy to change in one place.
 * An empty [TAGLINE] is not shown, and the header does not keep a gap for it.
 */
object Brand {
    const val TAGLINE = "Your homelab, at a glance."

    /** Used only on the privacy and terms pages. */
    const val SUPPORT_EMAIL = "heems.sec@gmail.com"

    /** Public policy URL. The site stays unpublished until the first signed release. */
    const val PRIVACY_URL = "https://heemsec.github.io/labdeck-app/privacy.html"
}

fun showsTagline(line: String): Boolean = line.isNotBlank()
