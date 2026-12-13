package tz.uganilink.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

@Composable
internal fun ZanaLogo(modifier: Modifier = Modifier) {
    Image(painter = painterResource(R.drawable.zana_logo), contentDescription = "Zana", modifier = modifier, contentScale = ContentScale.Fit)
}

@Composable
internal fun PaymentNetworkExamples(lang: String) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr(lang,
            "Payment network examples. Availability depends on DPO and the merchant account; choose a method at checkout.",
            "Mifano ya mitandao ya malipo. Upatikanaji hutegemea DPO na akaunti ya mfanyabiashara; chagua njia wakati wa malipo."),
            style = MaterialTheme.typography.bodySmall)
        listOf(listOf(R.drawable.halopesa to "HaloPesa", R.drawable.mpesa to "M-Pesa"),
            listOf(R.drawable.airtel_money to "Airtel Money", R.drawable.yas to "Yas")).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { (image, name) ->
                    Image(painterResource(image), contentDescription = name,
                        modifier = Modifier.width(90.dp).height(48.dp), contentScale = ContentScale.Fit)
                }
            }
        }
    }
}
