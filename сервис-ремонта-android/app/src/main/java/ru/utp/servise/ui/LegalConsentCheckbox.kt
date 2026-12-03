package ru.utp.servise.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun LegalConsentCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val linkStyles = TextLinkStyles(
        style = SpanStyle(
            color = UtpBlue,
            textDecoration = TextDecoration.Underline,
        ),
    )
    val consentText = buildAnnotatedString {
        append("Я ознакомлен(а) с ")
        withLink(LinkAnnotation.Url(LegalDocumentUrls.PRIVACY_POLICY, linkStyles)) {
            append("Политикой обработки персональных данных")
        }
        append(" и даю ")
        withLink(LinkAnnotation.Url(LegalDocumentUrls.PERSONAL_DATA_CONSENT, linkStyles)) {
            append("согласие на обработку")
        }
        append(" и ")
        withLink(LinkAnnotation.Url(LegalDocumentUrls.PERSONAL_DATA_DISTRIBUTION, linkStyles)) {
            append("распространение")
        }
        append(" персональных данных.")
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                onValueChange = onCheckedChange,
                role = Role.Checkbox,
            )
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            modifier = Modifier.padding(top = 1.dp),
        )
        Text(
            text = consentText,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            color = UtpInk,
            modifier = Modifier.padding(start = 4.dp, top = 6.dp),
        )
    }
}
