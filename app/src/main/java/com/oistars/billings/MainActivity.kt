package com.oistars.billings

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.AuthGatedBillingRoot
import com.example.ui.theme.MyApplicationTheme
import com.stripe.android.PaymentConfiguration
import com.stripe.android.paymentsheet.PaymentSheet
import com.stripe.android.paymentsheet.PaymentSheetResult

class MainActivity : ComponentActivity() {
    private var paymentSheet: PaymentSheet? = null
    private var activeResultHandler: ((PaymentSheetResult) -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        paymentSheet = PaymentSheet.Builder { result ->
            activeResultHandler?.invoke(result)
        }.build(this)

        enableEdgeToEdge()
        setContent {
            var isDarkTheme by remember { mutableStateOf(false) }

            MyApplicationTheme(darkTheme = isDarkTheme) {
                AuthGatedBillingRoot(
                    isDarkTheme = isDarkTheme,
                    onToggleDarkTheme = { isDarkTheme = it },
                    onPresentStripePaymentSheet = { session, onResult ->
                        activeResultHandler = onResult
                        PaymentConfiguration.init(applicationContext, session.publishableKey)
                        val config = PaymentSheet.Configuration.Builder("Oistars Billings")
                            .defaultBillingDetails(
                                PaymentSheet.BillingDetails(
                                    name = session.customerName,
                                    email = session.customerEmail.ifBlank { null }
                                )
                            )
                            .allowsDelayedPaymentMethods(true)
                            .build()
                        paymentSheet?.presentWithPaymentIntent(
                            paymentIntentClientSecret = session.clientSecret,
                            configuration = config
                        )
                    }
                )
            }
        }
    }
}
