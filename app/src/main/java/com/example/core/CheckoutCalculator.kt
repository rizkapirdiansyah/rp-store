package com.example.core

import com.example.model.CartItem
import com.example.model.ShippingMethod
import kotlin.math.min
import kotlin.math.roundToLong

data class CheckoutSummary(
    val subtotalIdr: Long,
    val discountIdr: Long,
    val shippingCostIdr: Long,
    val taxIdr: Long,
    val totalIdr: Long,
    val appliedPromoCode: String,
    val promoMessage: String? = null,
    val isPromoValid: Boolean = false
)

data class ShippingAddressInput(
    val recipientName: String = "",
    val recipientPhone: String = "",
    val addressLine: String = "",
    val city: String = "",
    val postalCode: String = ""
)

data class ValidationResult(
    val isValid: Boolean,
    val errorMessage: String? = null
)

object CheckoutCalculator {
    const val PPN_RATE = 0.11
    const val FREE_STANDARD_THRESHOLD_IDR = 500_000L

    fun calculate(
        items: List<CartItem>,
        shippingMethod: ShippingMethod,
        rawPromoCode: String
    ): CheckoutSummary {
        val subtotal = items.sumOf { item ->
            item.unitPriceIdr.coerceAtLeast(0L) * item.quantity.coerceAtLeast(0L)
        }
        if (subtotal <= 0L) {
            return CheckoutSummary(
                subtotalIdr = 0L,
                discountIdr = 0L,
                shippingCostIdr = 0L,
                taxIdr = 0L,
                totalIdr = 0L,
                appliedPromoCode = ""
            )
        }

        val normalizedPromo = rawPromoCode.trim().uppercase()
        var discount = 0L
        var freeShippingOverride = false
        var promoMessage: String? = null
        var isPromoValid = false

        when (normalizedPromo) {
            "" -> Unit
            "RPSHOP10" -> {
                discount = min((subtotal * 0.10).roundToLong(), 150_000L)
                isPromoValid = true
                promoMessage = "10% off applied (max Rp 150.000)"
            }
            "HEMAT25" -> {
                if (subtotal >= 200_000L) {
                    discount = 25_000L
                    isPromoValid = true
                    promoMessage = "Rp 25.000 instant discount applied"
                } else {
                    promoMessage = "HEMAT25 requires minimum subtotal of Rp 200.000"
                }
            }
            "FREESHIP" -> {
                freeShippingOverride = true
                isPromoValid = true
                promoMessage = "Free shipping applied"
            }
            else -> {
                promoMessage = "Unknown promo code. Try RPSHOP10, HEMAT25, or FREESHIP"
            }
        }

        val baseShipping = when (shippingMethod) {
            ShippingMethod.STANDARD -> {
                if (subtotal >= FREE_STANDARD_THRESHOLD_IDR) 0L else shippingMethod.baseCostIdr
            }
            ShippingMethod.EXPRESS -> shippingMethod.baseCostIdr
            ShippingMethod.SAME_DAY -> shippingMethod.baseCostIdr
        }

        val shippingCost = if (freeShippingOverride && shippingMethod != ShippingMethod.SAME_DAY) {
            0L
        } else {
            baseShipping
        }

        val taxableAmount = (subtotal - discount).coerceAtLeast(0L)
        val taxIdr = (taxableAmount * PPN_RATE).roundToLong()
        val totalIdr = (taxableAmount + shippingCost + taxIdr).coerceAtLeast(0L)

        return CheckoutSummary(
            subtotalIdr = subtotal,
            discountIdr = discount,
            shippingCostIdr = shippingCost,
            taxIdr = taxIdr,
            totalIdr = totalIdr,
            appliedPromoCode = if (isPromoValid) normalizedPromo else "",
            promoMessage = promoMessage,
            isPromoValid = isPromoValid
        )
    }

    fun validateShippingAddress(input: ShippingAddressInput): ValidationResult {
        val name = input.recipientName.trim()
        val phone = input.recipientPhone.trim()
        val address = input.addressLine.trim()
        val city = input.city.trim()
        val postal = input.postalCode.trim()

        return when {
            name.length < 2 || name.length > 100 ->
                ValidationResult(false, "Recipient name must be 2 to 100 characters.")
            phone.length < 7 || phone.length > 25 || !phone.all { it.isDigit() || it == '+' || it == '-' || it == ' ' } ->
                ValidationResult(false, "Enter a valid phone number (7–25 digits).")
            address.length < 5 || address.length > 300 ->
                ValidationResult(false, "Street address must be at least 5 characters.")
            city.length < 2 || city.length > 80 ->
                ValidationResult(false, "Enter a valid city name.")
            postal.length < 3 || postal.length > 15 ->
                ValidationResult(false, "Enter a valid postal code.")
            else -> ValidationResult(true)
        }
    }
}
