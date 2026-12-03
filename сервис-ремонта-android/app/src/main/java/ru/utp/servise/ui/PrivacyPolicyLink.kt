package ru.utp.servise.ui

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler

@Composable
private fun LegalDocumentLink(
    url: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    val uriHandler = LocalUriHandler.current

    TextButton(
        onClick = { uriHandler.openUri(url) },
        modifier = modifier,
    ) {
        Text(label)
    }
}

@Composable
internal fun PrivacyPolicyLink(modifier: Modifier = Modifier) {
    LegalDocumentLink(
        url = LegalDocumentUrls.PRIVACY_POLICY,
        label = "Политика обработки персональных данных",
        modifier = modifier,
    )
}

@Composable
internal fun PersonalDataConsentLink(modifier: Modifier = Modifier) {
    LegalDocumentLink(
        url = LegalDocumentUrls.PERSONAL_DATA_CONSENT,
        label = "Согласие на обработку и распространение персональных данных",
        modifier = modifier,
    )
}
