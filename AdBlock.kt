package com.abdownloadmanager.android.pages.browser

object AdBlock {
    private val hosts = listOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com", "googletagservices.com",
        "google-analytics.com", "adservice.google.com", "adnxs.com", "adsrvr.org", "taboola.com",
        "outbrain.com", "criteo.com", "criteo.net", "popads.net", "popcash.net", "propellerads.com",
        "adsterra.com", "exoclick.com", "juicyads.com", "scorecardresearch.com",
        "yektanet.com", "tapsell.ir", "mediaad.org", "adro.co", "sabavision.com", "kaprila.com",
    )

    fun blocks(host: String?): Boolean =
        host != null && hosts.any { host == it || host.endsWith(".$it") }

    const val HIDE_SCRIPT = "(function(){var s=document.createElement('style');" +
        "s.textContent='ins.adsbygoogle,[id^=google_ads],[id^=div-gpt-ad],iframe[src*=doubleclick],.adsbox,[id*=yektanet]{display:none!important}';" +
        "document.documentElement.appendChild(s)})()"

    private val media = listOf(".mp4", ".webm", ".mkv", ".mp3", ".m4a")
    fun isMedia(path: String?): Boolean = path != null && media.any { path.endsWith(it, ignoreCase = true) }
}
