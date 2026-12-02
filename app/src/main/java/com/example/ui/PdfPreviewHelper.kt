package com.example.ui

import android.net.Uri
import androidx.compose.ui.platform.ComposeView
import com.example.ui.theme.MyApplicationTheme

object PdfPreviewHelper {
    @JvmStatic
    fun renderPreview(composeView: ComposeView, uris: List<Uri>, title: String = "Document Page Preview") {
        composeView.setContent {
            MyApplicationTheme {
                PdfPreviewComponent(uris = uris, title = title)
            }
        }
    }
}
