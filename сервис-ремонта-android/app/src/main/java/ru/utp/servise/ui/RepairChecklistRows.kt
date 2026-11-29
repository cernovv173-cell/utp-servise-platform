package ru.utp.servise.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun RepairChecklistChoiceRow(
    label: String,
    value: Boolean?,
    yesLabel: String,
    noLabel: String,
    enabled: Boolean,
    onChange: (Boolean?) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(label, modifier = Modifier.weight(1f), fontSize = 12.sp, color = UtpInk)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Checkbox(
                checked = value == true,
                enabled = enabled,
                onCheckedChange = { checked -> onChange(if (checked) true else null) },
            )
            Text(yesLabel, fontSize = 9.sp, fontWeight = FontWeight.Medium, color = UtpMuted)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Checkbox(
                checked = value == false,
                enabled = enabled,
                onCheckedChange = { checked -> onChange(if (checked) false else null) },
            )
            Text(noLabel, fontSize = 9.sp, fontWeight = FontWeight.Medium, color = UtpMuted)
        }
    }
}
