package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.example.core.CheckoutCalculator
import com.example.core.ShippingAddressInput
import com.example.core.UiState
import com.example.data.MidtransConfigStatus
import com.example.model.CartItem
import com.example.model.PaymentMethod
import com.example.model.ShippingMethod
import com.example.ui.screens.CartScreen
import com.example.ui.screens.CheckoutScreen
import com.example.ui.theme.RpShopTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `app branding and firestore database config exist`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("RP SHOP", context.getString(R.string.app_name))
        assertEquals(
            "ai-studio-android-rpshop-47dcff23-cec9-40df-a79a-6debeb375202",
            context.getString(R.string.firestore_database_id)
        )
    }

    @Test
    fun `cart screen renders items and checkout button`() {
        val cartItems = listOf(
            CartItem(
                id = "prod_1",
                userId = "u1",
                productId = "prod_1",
                productName = "RP Aero ANC Headphones",
                productCategory = "Audio",
                unitPriceIdr = 1_500_000L,
                quantity = 2L
            )
        )
        composeRule.setContent {
            RpShopTheme {
                CartScreen(
                    cartState = UiState.Success(cartItems),
                    onOpenProduct = {},
                    onUpdateQuantity = { _, _ -> },
                    onRemoveItem = {},
                    onProceedToCheckout = {},
                    onExploreCatalog = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("RP Aero ANC Headphones").assertIsDisplayed()
        composeRule.onNodeWithTag("proceed_to_checkout_button").assertIsDisplayed()
    }

    @Test
    fun `checkout screen displays calculated summary and Midtrans notice`() {
        val items = listOf(
            CartItem(
                id = "prod_1",
                userId = "u1",
                productId = "prod_1",
                productName = "Nordic Watch",
                productCategory = "Accessories",
                unitPriceIdr = 400_000L,
                quantity = 1L
            )
        )
        val summary = CheckoutCalculator.calculate(items, ShippingMethod.STANDARD, "RPSHOP10")
        composeRule.setContent {
            RpShopTheme {
                CheckoutScreen(
                    address = ShippingAddressInput(
                        recipientName = "Rizka",
                        recipientPhone = "08123456789",
                        addressLine = "Jl. Merdeka 10",
                        city = "Jakarta",
                        postalCode = "10110"
                    ),
                    shippingMethod = ShippingMethod.STANDARD,
                    paymentMethod = PaymentMethod.MIDTRANS_SNAP,
                    promoCode = "RPSHOP10",
                    summary = summary,
                    midtransConfigStatus = MidtransConfigStatus(
                        isClientKeyConfigured = false,
                        isMerchantServerConfigured = false
                    ),
                    isSubmitting = false,
                    onAddressChange = {},
                    onShippingMethodSelect = {},
                    onPaymentMethodSelect = {},
                    onPromoCodeChange = {},
                    onPlaceOrder = {},
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("place_order_button").assertIsDisplayed()
        composeRule.onNodeWithText("PPN Tax (11%)").assertIsDisplayed()
    }
}
