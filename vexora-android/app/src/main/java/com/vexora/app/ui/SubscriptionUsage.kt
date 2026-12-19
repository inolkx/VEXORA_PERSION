package com.vexora.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vexora.app.R
import com.vexora.app.data.Subscription
import com.vexora.app.ui.theme.VexoraGraphite
import com.vexora.app.ui.theme.VexoraRed

@Composable
fun SubscriptionUsage(sub: Subscription) {
    val used = sub.upload + sub.download
    val hasLimit = sub.total > 0
    val nowSec = System.currentTimeMillis() / 1000

    Text(
        text = stringResource(
            R.string.sub_usage,
            bytesText(used),
            if (hasLimit) bytesText(sub.total) else stringResource(R.string.sub_unlimited)
        ),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface
    )

    if (hasLimit) {
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { (used.toFloat() / sub.total).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
            color = VexoraRed,
            trackColor = VexoraGraphite
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.sub_remaining, bytesText((sub.total - used).coerceAtLeast(0))),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    Spacer(Modifier.height(6.dp))
    val expireText = when {
        sub.expire <= 0 -> stringResource(R.string.sub_no_expire)
        sub.expire <= nowSec -> stringResource(R.string.sub_expired)
        else -> stringResource(
            R.string.sub_expire_days,
            dateText(sub.expire),
            ((sub.expire - nowSec) / 86400).toInt()
        )
    }
    Text(
        text = expireText,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
