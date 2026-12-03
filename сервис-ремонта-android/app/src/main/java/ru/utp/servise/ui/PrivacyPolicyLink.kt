package ru.utp.servise.ui

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler

@Composable
internal fun PrivacyPolicyLink(modifier: Modifier = Modifier) {
    val uriHandler = LocalUriHandler.current

    TextButton(
        onClick = { uriHandler.openUri(LegalDocumentUrls.PRIVACY_POLICY) },
        modifier = modifier,
    ) {
        Text("Политика обработки персональных данных")
    }
}
