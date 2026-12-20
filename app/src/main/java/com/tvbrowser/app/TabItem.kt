package com.tvbrowser.app

import android.graphics.Bitmap
import android.webkit.WebView
import java.util.UUID

data class TabItem(
    val id: String = UUID.randomUUID().toString(),
    val webView: WebView,
    var title: String = "Nueva pestaña",
    var url: String = "https://www.google.com",
    var preview: Bitmap? = null
)
