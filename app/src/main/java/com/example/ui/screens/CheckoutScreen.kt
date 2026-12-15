package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.CheckoutSummary
import com.example.core.CurrencyFormatter
import com.example.core.ShippingAddressInput
import com.example.data.MidtransConfigStatus
import com.example.model.PaymentMethod
import com.example.model.ShippingMethod
import com.example.ui.theme.BrandAmberSoft
import com.example.ui.theme.BrandEmerald

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CheckoutScreen(
    address: ShippingAddressInput,
    shippingMethod: ShippingMethod,
    paymentMethod: PaymentMethod,
    promoCode: String,
    summary: CheckoutSummary,
    midtransConfigStatus: MidtransConfigStatus,
    isSubmitting: Boolean,
    onAddressChange: (ShippingAddressInput) -> Unit,
    onShippingMethodSelect: (ShippingMethod) -> Unit,
    onPaymentMethodSelect: (PaymentMethod) -> Unit,
    onPromoCodeChange: (String) -> Unit,
    onPlaceOrder: () -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Checkout") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Grand Total", style = MaterialTheme.typography.labelSmall)
                        Text(
                            text = CurrencyFormatter.formatIdr(summary.totalIdr),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Button(
                        onClick = onPlaceOrder,
                        enabled = !isSubmitting && summary.subtotalIdr > 0L,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .heightIn(min = 52.dp)
                            .testTag("place_order_button")
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (paymentMethod == PaymentMethod.COD) "Place Order" else "Place Order & Pay"
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 700.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Shipping Destination", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(
                            value = address.recipientName,
                            onValueChange = { onAddressChange(address.copy(recipientName = it)) },
                            label = { Text("Recipient Full Name") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("checkout_name_input")
                        )
                        OutlinedTextField(
                            value = address.recipientPhone,
                            onValueChange = { onAddressChange(address.copy(recipientPhone = it)) },
                            label = { Text("Phone Number") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("checkout_phone_input")
                        )
                        OutlinedTextField(
                            value = address.addressLine,
                            onValueChange = { onAddressChange(address.copy(addressLine = it)) },
                            label = { Text("Street Address") },
                            minLines = 2,
                            maxLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("checkout_address_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = address.city,
                                onValueChange = { onAddressChange(address.copy(city = it)) },
                                label = { Text("City") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1.4f)
                                    .testTag("checkout_city_input")
                            )
                            OutlinedTextField(
                                value = address.postalCode,
                                onValueChange = { onAddressChange(address.copy(postalCode = it)) },
                                label = { Text("Postal Code") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("checkout_postal_input")
                            )
                        }
                    }
                }

                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Delivery Method", style = MaterialTheme.typography.titleMedium)
                        ShippingMethod.entries.forEach { method ->
                            val cost = if (method == ShippingMethod.STANDARD &&
                                summary.subtotalIdr >= 500_000L
                            ) 0L else method.baseCostIdr
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onShippingMethodSelect(method) }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = shippingMethod == method,
                                    onClick = { onShippingMethodSelect(method) }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(method.label, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        method.eta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = if (cost == 0L) "FREE" else CurrencyFormatter.formatIdr(cost),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (cost == 0L) BrandEmerald else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Promo Code", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(
                            value = promoCode,
                            onValueChange = onPromoCodeChange,
                            placeholder = { Text("Enter promo code") },
                            leadingIcon = { Icon(Icons.Rounded.LocalOffer, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("checkout_promo_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("RPSHOP10", "HEMAT25", "FREESHIP").forEach { code ->
                                AssistChip(
                                    onClick = { onPromoCodeChange(code) },
                                    label = { Text(code) }
                                )
                            }
                        }
                        if (summary.promoMessage != null) {
                            Text(
                                text = summary.promoMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (summary.isPromoValid) BrandEmerald else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Payment Method (Midtrans Gateway)", style = MaterialTheme.typography.titleMedium)
                        PaymentMethod.entries.forEach { method ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPaymentMethodSelect(method) }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = paymentMethod == method,
                                    onClick = { onPaymentMethodSelect(method) }
                                )
                                Column {
                                    Text(method.label, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        method.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (!midtransConfigStatus.isFullyConfigured && paymentMethod != PaymentMethod.COD) {
                            Surface(
                                color = BrandAmberSoft,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        Icons.Rounded.Info,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Midtrans Secrets required for live Snap checkout: ${midtransConfigStatus.missingFields.joinToString(", ")}. Orders can still be created in Awaiting Payment status.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        }
                    }
                }

                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Order Summary", style = MaterialTheme.typography.titleMedium)
                        SummaryRow("Subtotal", CurrencyFormatter.formatIdr(summary.subtotalIdr))
                        if (summary.discountIdr > 0L) {
                            SummaryRow(
                                "Promo Discount (${summary.appliedPromoCode})",
                                "-${CurrencyFormatter.formatIdr(summary.discountIdr)}"
                            )
                        }
                        SummaryRow(
                            "Shipping (${shippingMethod.label})",
                            if (summary.shippingCostIdr == 0L) "FREE" else CurrencyFormatter.formatIdr(summary.shippingCostIdr)
                        )
                        SummaryRow("PPN Tax (11%)", CurrencyFormatter.formatIdr(summary.taxIdr))
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Total", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                CurrencyFormatter.formatIdr(summary.totalIdr),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
    }
}
