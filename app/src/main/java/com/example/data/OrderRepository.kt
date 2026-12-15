package com.example.data

import com.example.core.CheckoutSummary
import com.example.core.OperationType
import com.example.core.ShippingAddressInput
import com.example.core.handleFirestoreError
import com.example.model.CartItem
import com.example.model.Order
import com.example.model.OrderStatus
import com.example.model.PaymentMethod
import com.example.model.PaymentStatus
import com.example.model.Product
import com.example.model.ShippingMethod
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

class OrderRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing orders.")
    }

    fun observeCustomerOrders(userId: String): Flow<List<Order>> = flow {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank() || uid != userId) {
            emit(emptyList())
            return@flow
        }
        val path = "orders"
        emitAll(
            db.collection(path)
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Order::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeAllOrdersAsAdmin(): Flow<List<Order>> = flow {
        val uid = requireUserId()
        val path = "orders"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Order::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createOrderFromCart(
        cartItems: List<CartItem>,
        productsById: Map<String, Product>,
        summary: CheckoutSummary,
        address: ShippingAddressInput,
        shippingMethod: ShippingMethod,
        paymentMethod: PaymentMethod
    ): Result<Order> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("Must be signed in to checkout."))
        val uid = user.uid
        var orderPath = "orders"
        return try {
            require(cartItems.isNotEmpty()) { "Cart is empty." }
            require(cartItems.size <= 50) { "Maximum 50 line items per order." }

            val orderRef = db.collection("orders").document()
            orderPath = orderRef.path
            val datePrefix = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
            val randomSuffix = Random.nextInt(1000, 9999)
            val orderNumber = "RP-$datePrefix-$randomSuffix"

            val lineMaps = cartItems.map { item ->
                mapOf(
                    "productId" to item.productId,
                    "productName" to item.productName.take(120),
                    "unitPriceIdr" to item.unitPriceIdr,
                    "quantity" to item.quantity
                )
            }

            val customerName = (user.displayName?.takeIf { it.isNotBlank() } ?: address.recipientName).trim().take(100)
            val customerEmail = (user.email?.takeIf { it.isNotBlank() } ?: "shopper@rpshop.id").trim().take(150)

            val payload = mapOf(
                "userId" to uid,
                "orderNumber" to orderNumber,
                "customerName" to customerName,
                "customerEmail" to customerEmail,
                "items" to lineMaps,
                "subtotalIdr" to summary.subtotalIdr,
                "discountIdr" to summary.discountIdr,
                "shippingCostIdr" to summary.shippingCostIdr,
                "taxIdr" to summary.taxIdr,
                "totalIdr" to summary.totalIdr,
                "promoCode" to summary.appliedPromoCode.take(30),
                "shippingMethod" to shippingMethod.name,
                "recipientName" to address.recipientName.trim().take(100),
                "recipientPhone" to address.recipientPhone.trim().take(25),
                "shippingAddressLine" to address.addressLine.trim().take(300),
                "shippingCity" to address.city.trim().take(80),
                "shippingPostalCode" to address.postalCode.trim().take(15),
                "paymentMethod" to paymentMethod.name,
                "paymentStatus" to PaymentStatus.PENDING_PAYMENT.name,
                "orderStatus" to OrderStatus.PENDING.name,
                "midtransToken" to "",
                "midtransRedirectUrl" to "",
                "trackingNumber" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            batch.set(orderRef, payload)

            cartItems.forEach { cartItem ->
                val product = productsById[cartItem.productId]
                if (product != null && product.active && product.stock >= cartItem.quantity && cartItem.quantity > 0L) {
                    val newStock = (product.stock - cartItem.quantity).coerceAtLeast(0L)
                    val productRef = db.collection("products").document(cartItem.productId)
                    batch.update(
                        productRef,
                        mapOf(
                            "stock" to newStock,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                val cartRef = db.collection("users").document(uid).collection("cart").document(cartItem.productId)
                batch.delete(cartRef)
            }

            batch.commit().await()
            val createdOrder = orderRef.get().await()
                .toObject(Order::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: Order(
                    id = orderRef.id,
                    userId = uid,
                    orderNumber = orderNumber,
                    customerName = customerName,
                    customerEmail = customerEmail,
                    subtotalIdr = summary.subtotalIdr,
                    discountIdr = summary.discountIdr,
                    shippingCostIdr = summary.shippingCostIdr,
                    taxIdr = summary.taxIdr,
                    totalIdr = summary.totalIdr,
                    promoCode = summary.appliedPromoCode,
                    shippingMethod = shippingMethod.name,
                    recipientName = address.recipientName.trim(),
                    recipientPhone = address.recipientPhone.trim(),
                    shippingAddressLine = address.addressLine.trim(),
                    shippingCity = address.city.trim(),
                    shippingPostalCode = address.postalCode.trim(),
                    paymentMethod = paymentMethod.name,
                    paymentStatus = PaymentStatus.PENDING_PAYMENT.name,
                    orderStatus = OrderStatus.PENDING.name
                )
            Result.success(createdOrder)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, orderPath)
            Result.failure(e)
        }
    }

    suspend fun attachMidtransSession(
        orderId: String,
        token: String,
        redirectUrl: String,
        paymentStatus: PaymentStatus = PaymentStatus.PENDING_PAYMENT
    ): Result<Unit> {
        val path = "orders/$orderId"
        return try {
            requireUserId()
            db.collection("orders").document(orderId).update(
                mapOf(
                    "midtransToken" to token.take(200),
                    "midtransRedirectUrl" to redirectUrl.take(500),
                    "paymentStatus" to paymentStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun cancelPendingOrder(orderId: String): Result<Unit> {
        val path = "orders/$orderId"
        return try {
            requireUserId()
            db.collection("orders").document(orderId).update(
                mapOf(
                    "orderStatus" to OrderStatus.CANCELLED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateOrderAsAdmin(
        orderId: String,
        orderStatus: OrderStatus,
        paymentStatus: PaymentStatus,
        trackingNumber: String
    ): Result<Unit> {
        val path = "orders/$orderId"
        return try {
            requireUserId()
            db.collection("orders").document(orderId).update(
                mapOf(
                    "orderStatus" to orderStatus.name,
                    "paymentStatus" to paymentStatus.name,
                    "trackingNumber" to trackingNumber.trim().take(80),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
