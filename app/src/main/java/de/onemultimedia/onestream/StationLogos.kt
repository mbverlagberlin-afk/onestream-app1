package de.onemultimedia.onestream

/** Original-Logos der Sender. Sie gehören den jeweiligen Sendern und dienen nur dazu, sie wiederzuerkennen. */
object StationLogos {
    class Logo(val res: Int, val dark: Boolean = false)

    fun of(name: String): Logo? = when (name) {
        "radioeins" -> Logo(R.drawable.s_radioeins)
        "rbb 88.8" -> Logo(R.drawable.s_rbb888)
        "rbb24 Inforadio" -> Logo(R.drawable.s_inforadio)
        "Fritz" -> Logo(R.drawable.s_fritz)
        "98.8 KISS FM" -> Logo(R.drawable.s_kissfm)
        "JAM FM" -> Logo(R.drawable.s_jamfm)
        "104.6 RTL" -> Logo(R.drawable.s_rtl, dark = true)
        "FluxFM" -> Logo(R.drawable.s_fluxfm, dark = true)
        "Deutschlandfunk Kultur" -> Logo(R.drawable.s_dlfkultur)
        "Deutschlandfunk Nova" -> Logo(R.drawable.s_dlfnova)
        else -> null
    }
}
