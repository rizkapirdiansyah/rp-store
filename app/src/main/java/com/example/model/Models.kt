package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ProductCategory(val label: String) {
    ELECTRONICS("Electronics"),
    FASHION("Fashion"),
    FOOTWEAR("Footwear"),
    AUDIO("Audio"),
    ACCESSORIES("Accessories");

    companion object {
        fun fromRaw(raw: String): ProductCategory =
            entries.firstOrNull { it.label.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: ACCESSORIES
    }
}

enum class ProductSortOption(val label: String) {
    FEATURED("Featured"),
    PRICE_LOW_HIGH("Price: Low to High"),
    PRICE_HIGH_LOW("Price: High to Low"),
    TOP_RATED("Top Rated")
}

enum class ShippingMethod(val label: String, val eta: String, val baseCostIdr: Long) {
    STANDARD("Standard Delivery", "3–5 business days (Free over Rp 500.000)", 18_000L),
    EXPRESS("Express Courier", "1–2 business days", 35_000L),
    SAME_DAY("Same-Day Instant", "Arrives today before 21:00", 55_000L);

    companion object {
        fun fromRaw(raw: String): ShippingMethod =
            entries.firstOrNull { it.name == raw } ?: STANDARD
    }
}

enum class PaymentMethod(val label: String, val subtitle: String) {
    MIDTRANS_SNAP("Midtrans Snap", "Cards, Virtual Account, QRIS & GoPay"),
    BANK_TRANSFER("Bank Transfer (VA)", "BCA, Mandiri, BNI, BRI Virtual Account"),
    EWALLET("E-Wallet", "GoPay, OVO, ShopeePay, QRIS"),
    COD("Cash on Delivery", "Pay courier upon delivery");

    companion object {
        fun fromRaw(raw: String): PaymentMethod =
            entries.firstOrNull { it.name == raw } ?: MIDTRANS_SNAP
    }
}

enum class PaymentStatus(val label: String) {
    PENDING_PAYMENT("Awaiting Payment"),
    PAID("Paid"),
    FAILED("Payment Failed"),
    EXPIRED("Expired");

    companion object {
        fun fromRaw(raw: String): PaymentStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING_PAYMENT
    }
}

enum class OrderStatus(val label: String) {
    PENDING("Pending"),
    PROCESSING("Processing"),
    SHIPPED("Shipped"),
    DELIVERED("Delivered"),
    CANCELLED("Cancelled");

    companion object {
        fun fromRaw(raw: String): OrderStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String = "",
    val phone: String = "",
    val defaultAddress: String = "",
    val defaultCity: String = "",
    val defaultPostalCode: String = "",
    val role: String = "customer",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val isAdminRole: Boolean
        get() = role == "admin"
}

@Keep
@IgnoreExtraProperties
data class Product(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    val category: String = ProductCategory.ACCESSORIES.label,
    val priceIdr: Long = 0L,
    val originalPriceIdr: Long = 0L,
    val stock: Long = 0L,
    val imageUrl: String = "",
    val rating: Double = 4.5,
    val reviewCount: Long = 0L,
    val featured: Boolean = false,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val discountPercent: Int
        get() = if (originalPriceIdr > priceIdr && originalPriceIdr > 0L) {
            (((originalPriceIdr - priceIdr).toDouble() / originalPriceIdr.toDouble()) * 100.0).toInt()
        } else 0
}

@Keep
@IgnoreExtraProperties
data class CartItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val productId: String = "",
    val productName: String = "",
    val productCategory: String = "",
    val productImageUrl: String = "",
    val unitPriceIdr: Long = 0L,
    val quantity: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val lineTotalIdr: Long
        get() = unitPriceIdr * quantity
}

@Keep
@IgnoreExtraProperties
data class WishlistItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val productId: String = "",
    val productName: String = "",
    val productCategory: String = "",
    val productImageUrl: String = "",
    val priceIdr: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class OrderLineItem(
    val productId: String = "",
    val productName: String = "",
    val unitPriceIdr: Long = 0L,
    val quantity: Long = 1L
)

@Keep
@IgnoreExtraProperties
data class Order(
    @DocumentId val id: String = "",
    val userId: String = "",
    val orderNumber: String = "",
    val customerName: String = "",
    val customerEmail: String = "",
    val items: List<OrderLineItem> = emptyList(),
    val subtotalIdr: Long = 0L,
    val discountIdr: Long = 0L,
    val shippingCostIdr: Long = 0L,
    val taxIdr: Long = 0L,
    val totalIdr: Long = 0L,
    val promoCode: String = "",
    val shippingMethod: String = ShippingMethod.STANDARD.name,
    val recipientName: String = "",
    val recipientPhone: String = "",
    val shippingAddressLine: String = "",
    val shippingCity: String = "",
    val shippingPostalCode: String = "",
    val paymentMethod: String = PaymentMethod.MIDTRANS_SNAP.name,
    val paymentStatus: String = PaymentStatus.PENDING_PAYMENT.name,
    val orderStatus: String = OrderStatus.PENDING.name,
    val midtransToken: String = "",
    val midtransRedirectUrl: String = "",
    val trackingNumber: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
