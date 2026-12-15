package com.example

import com.example.core.CheckoutCalculator
import com.example.core.CurrencyFormatter
import com.example.core.ShippingAddressInput
import com.example.data.MidtransRepository
import com.example.model.CartItem
import com.example.model.OrderStatus
import com.example.model.PaymentStatus
import com.example.model.ProductCategory
import com.example.model.ShippingMethod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RpShopUnitTest {

    @Test
    fun `currency formatter formats IDR cleanly`() {
        assertEquals("Rp 1.499.000", CurrencyFormatter.formatIdr(1_499_000L))
        assertEquals("Rp 0", CurrencyFormatter.formatIdr(0L))
    }

    @Test
    fun `checkout calculator applies free standard shipping over 500k and 11 percent tax`() {
        val items = listOf(
            CartItem(productId = "p1", unitPriceIdr = 600_000L, quantity = 1L)
        )
        val summary = CheckoutCalculator.calculate(items, ShippingMethod.STANDARD, "")
        assertEquals(600_000L, summary.subtotalIdr)
        assertEquals(0L, summary.discountIdr)
        assertEquals(0L, summary.shippingCostIdr)
        assertEquals(66_000L, summary.taxIdr)
        assertEquals(666_000L, summary.totalIdr)
    }

    @Test
    fun `checkout calculator caps RPSHOP10 discount at 150k`() {
        val items = listOf(
            CartItem(productId = "p1", unitPriceIdr = 2_000_000L, quantity = 1L)
        )
        val summary = CheckoutCalculator.calculate(items, ShippingMethod.EXPRESS, "rpshop10")
        assertEquals(2_000_000L, summary.subtotalIdr)
        assertEquals(150_000L, summary.discountIdr)
        assertEquals(35_000L, summary.shippingCostIdr)
        assertEquals(203_500L, summary.taxIdr) // 11% of 1,850,000
        assertEquals(2_088_500L, summary.totalIdr)
        assertTrue(summary.isPromoValid)
    }

    @Test
    fun `checkout calculator enforces HEMAT25 minimum subtotal`() {
        val lowItems = listOf(CartItem(productId = "p1", unitPriceIdr = 150_000L, quantity = 1L))
        val invalid = CheckoutCalculator.calculate(lowItems, ShippingMethod.STANDARD, "HEMAT25")
        assertFalse(invalid.isPromoValid)
        assertEquals(0L, invalid.discountIdr)
        assertEquals(18_000L, invalid.shippingCostIdr)

        val validItems = listOf(CartItem(productId = "p1", unitPriceIdr = 250_000L, quantity = 1L))
        val valid = CheckoutCalculator.calculate(validItems, ShippingMethod.STANDARD, "HEMAT25")
        assertTrue(valid.isPromoValid)
        assertEquals(25_000L, valid.discountIdr)
    }

    @Test
    fun `shipping address validation catches invalid fields`() {
        val badPhone = CheckoutCalculator.validateShippingAddress(
            ShippingAddressInput("Rizka", "123", "Jl. Sudirman 1", "Jakarta", "12190")
        )
        assertFalse(badPhone.isValid)

        val valid = CheckoutCalculator.validateShippingAddress(
            ShippingAddressInput("Rizka", "+628123456789", "Jl. Sudirman No. 1", "Jakarta", "12190")
        )
        assertTrue(valid.isValid)
    }

    @Test
    fun `midtrans repository detects placeholder configuration`() {
        val unconfigured = MidtransRepository(
            clientKey = "SB-Mid-client-YOUR_CLIENT_KEY",
            merchantServerUrl = "https://your-midtrans-backend.example.com/"
        ).getConfigStatus()
        assertFalse(unconfigured.isFullyConfigured)
        assertEquals(2, unconfigured.missingFields.size)

        val configured = MidtransRepository(
            clientKey = "SB-Mid-client-real12345",
            merchantServerUrl = "https://pay.rpshop.id/api/"
        ).getConfigStatus()
        assertTrue(configured.isFullyConfigured)
    }

    @Test
    fun `enum safe parsers handle unknown schema values gracefully`() {
        assertEquals(OrderStatus.PENDING, OrderStatus.fromRaw("UNKNOWN_STATE"))
        assertEquals(PaymentStatus.PENDING_PAYMENT, PaymentStatus.fromRaw("WEIRD"))
        assertEquals(ProductCategory.ACCESSORIES, ProductCategory.fromRaw("UnknownCategory"))
    }
}
