package com.example.data

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.model.CartItem
import com.example.model.Product
import com.example.model.ProductCategory
import com.example.model.WishlistItem
import com.google.firebase.Firebase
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

class ShopRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing RP SHOP.")
    }

    fun observeCatalog(includeInactiveForAdmin: Boolean): Flow<List<Product>> = flow {
        val uid = requireUserId()
        val path = "products"
        val query = if (includeInactiveForAdmin) {
            db.collection(path)
        } else {
            db.collection(path).whereEqualTo("active", true)
        }
        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Product::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.featured }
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

    fun observeCart(userId: String): Flow<List<CartItem>> = flow {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank() || uid != userId) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/cart"
        emitAll(
            db.collection("users").document(userId).collection("cart")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CartItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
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

    fun observeWishlist(userId: String): Flow<List<WishlistItem>> = flow {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank() || uid != userId) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/wishlist"
        emitAll(
            db.collection("users").document(userId).collection("wishlist")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(WishlistItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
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

    suspend fun addToCart(product: Product, quantityToAdd: Long = 1L): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "users/$uid/cart/${product.id}"
        return try {
            require(product.id.isNotBlank()) { "Invalid product ID." }
            require(product.stock > 0L) { "${product.name} is currently out of stock." }
            require(quantityToAdd in 1L..99L) { "Quantity must be between 1 and 99." }

            val cartRef = db.collection("users").document(uid).collection("cart").document(product.id)
            val existing = cartRef.get().await()
            if (existing.exists()) {
                val currentQty = existing.getLong("quantity") ?: 0L
                val newQty = (currentQty + quantityToAdd).coerceAtMost(product.stock.coerceAtMost(99L))
                cartRef.update(
                    mapOf(
                        "productName" to product.name.take(120),
                        "productCategory" to product.category.take(60),
                        "productImageUrl" to product.imageUrl.take(600),
                        "unitPriceIdr" to product.priceIdr,
                        "quantity" to newQty,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val initialQty = quantityToAdd.coerceAtMost(product.stock.coerceAtMost(99L))
                cartRef.set(
                    mapOf(
                        "userId" to uid,
                        "productId" to product.id,
                        "productName" to product.name.take(120),
                        "productCategory" to product.category.take(60),
                        "productImageUrl" to product.imageUrl.take(600),
                        "unitPriceIdr" to product.priceIdr,
                        "quantity" to initialQty,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCartQuantity(productId: String, newQuantity: Long, maxStock: Long): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "users/$uid/cart/$productId"
        return try {
            val cartRef = db.collection("users").document(uid).collection("cart").document(productId)
            if (newQuantity <= 0L) {
                cartRef.delete().await()
            } else {
                val clamped = newQuantity.coerceIn(1L, maxStock.coerceIn(1L, 99L))
                cartRef.update(
                    mapOf(
                        "quantity" to clamped,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeFromCart(productId: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "users/$uid/cart/$productId"
        return try {
            db.collection("users").document(uid).collection("cart").document(productId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleWishlist(product: Product, currentlyWishlisted: Boolean): Result<Boolean> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "users/$uid/wishlist/${product.id}"
        return try {
            val docRef = db.collection("users").document(uid).collection("wishlist").document(product.id)
            if (currentlyWishlisted) {
                docRef.delete().await()
                Result.success(false)
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "productId" to product.id,
                        "productName" to product.name.take(120),
                        "productCategory" to product.category.take(60),
                        "productImageUrl" to product.imageUrl.take(600),
                        "priceIdr" to product.priceIdr,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveProductAsAdmin(product: Product, isNew: Boolean): Result<Unit> {
        var path = "products"
        return try {
            requireUserId()
            val name = product.name.trim()
            require(name.length in 2..120) { "Product name must be 2 to 120 characters." }
            require(product.priceIdr in 1_000L..500_000_000L) { "Price must be at least Rp 1.000." }
            require(product.stock in 0L..100_000L) { "Stock must be between 0 and 100,000." }
            val validCategory = ProductCategory.fromRaw(product.category).label

            val docRef = if (isNew || product.id.isBlank()) {
                db.collection("products").document()
            } else {
                db.collection("products").document(product.id)
            }
            path = docRef.path

            if (isNew || product.id.isBlank()) {
                docRef.set(
                    mapOf(
                        "name" to name,
                        "description" to product.description.trim().take(1500),
                        "category" to validCategory,
                        "priceIdr" to product.priceIdr,
                        "originalPriceIdr" to product.originalPriceIdr.coerceAtLeast(0L),
                        "stock" to product.stock,
                        "imageUrl" to product.imageUrl.trim().take(600),
                        "rating" to product.rating.coerceIn(0.0, 5.0),
                        "reviewCount" to product.reviewCount.coerceAtLeast(0L),
                        "featured" to product.featured,
                        "active" to product.active,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "name" to name,
                        "description" to product.description.trim().take(1500),
                        "category" to validCategory,
                        "priceIdr" to product.priceIdr,
                        "originalPriceIdr" to product.originalPriceIdr.coerceAtLeast(0L),
                        "stock" to product.stock,
                        "imageUrl" to product.imageUrl.trim().take(600),
                        "rating" to product.rating.coerceIn(0.0, 5.0),
                        "reviewCount" to product.reviewCount.coerceAtLeast(0L),
                        "featured" to product.featured,
                        "active" to product.active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteProductAsAdmin(productId: String): Result<Unit> {
        val path = "products/$productId"
        return try {
            requireUserId()
            require(productId.isNotBlank()) { "Product ID required." }
            db.collection("products").document(productId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun seedStarterCatalogAsAdmin(): Result<Int> {
        return try {
            requireUserId()
            val starterItems = listOf(
                mapOf(
                    "name" to "RP Aero ANC Studio Headphones",
                    "description" to "Flagship hybrid active noise-cancelling over-ear headphones with 42-hour battery life, multipoint Bluetooth 5.4, and memory-foam earcups.",
                    "category" to "Audio",
                    "priceIdr" to 1_499_000L,
                    "originalPriceIdr" to 1_899_000L,
                    "stock" to 18L,
                    "imageUrl" to "https://images.unsplash.com/photo-1505740420928-5e560c06d30e?auto=format&fit=crop&w=800&q=80",
                    "rating" to 4.9,
                    "reviewCount" to 128L,
                    "featured" to true,
                    "active" to true
                ),
                mapOf(
                    "name" to "Nordic Minimalist Chronograph",
                    "description" to "Brushed 316L stainless steel case with sapphire crystal glass and full-grain vegetable-tanned leather strap.",
                    "category" to "Accessories",
                    "priceIdr" to 1_250_000L,
                    "originalPriceIdr" to 1_450_000L,
                    "stock" to 12L,
                    "imageUrl" to "https://images.unsplash.com/photo-1523275335684-37898b6baf30?auto=format&fit=crop&w=800&q=80",
                    "rating" to 4.8,
                    "reviewCount" to 86L,
                    "featured" to true,
                    "active" to true
                ),
                mapOf(
                    "name" to "CloudStride Court Leather Sneakers",
                    "description" to "Low-top Italian calfskin sneakers engineered with dual-density EVA cushioning for all-day urban comfort.",
                    "category" to "Footwear",
                    "priceIdr" to 980_000L,
                    "originalPriceIdr" to 1_190_000L,
                    "stock" to 24L,
                    "imageUrl" to "https://images.unsplash.com/photo-1542291026-7eec264c27ff?auto=format&fit=crop&w=800&q=80",
                    "rating" to 4.7,
                    "reviewCount" to 214L,
                    "featured" to true,
                    "active" to true
                ),
                mapOf(
                    "name" to "RP Tactile Mechanical Keyboard 75%",
                    "description" to "Gasket-mounted aluminum wireless mechanical keyboard with hot-swappable switches, PBT keycaps, and RGB underglow.",
                    "category" to "Electronics",
                    "priceIdr" to 1_750_000L,
                    "originalPriceIdr" to 2_100_000L,
                    "stock" to 9L,
                    "imageUrl" to "https://images.unsplash.com/photo-1587829741301-dc798b83add3?auto=format&fit=crop&w=800&q=80",
                    "rating" to 4.9,
                    "reviewCount" to 64L,
                    "featured" to false,
                    "active" to true
                ),
                mapOf(
                    "name" to "Merino Structured Overshirt",
                    "description" to "Heavyweight breathable wool-blend overshirt tailored for smart-casual layering from studio to evening.",
                    "category" to "Fashion",
                    "priceIdr" to 649_000L,
                    "originalPriceIdr" to 799_000L,
                    "stock" to 30L,
                    "imageUrl" to "https://images.unsplash.com/photo-1591047139829-d91aecb6caea?auto=format&fit=crop&w=800&q=80",
                    "rating" to 4.6,
                    "reviewCount" to 52L,
                    "featured" to false,
                    "active" to true
                ),
                mapOf(
                    "name" to "Artisan Slim RFID Cardholder",
                    "description" to "Hand-stitched saddle leather card sleeve with RFID shield and quick-pull central strap.",
                    "category" to "Accessories",
                    "priceIdr" to 325_000L,
                    "originalPriceIdr" to 399_000L,
                    "stock" to 40L,
                    "imageUrl" to "https://images.unsplash.com/photo-1627123424574-724758594e93?auto=format&fit=crop&w=800&q=80",
                    "rating" to 4.8,
                    "reviewCount" to 109L,
                    "featured" to false,
                    "active" to true
                )
            )
            val batch = db.batch()
            starterItems.forEach { item ->
                val ref = db.collection("products").document()
                val payload = HashMap<String, Any>(item).apply {
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                batch.set(ref, payload)
            }
            batch.commit().await()
            Result.success(starterItems.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "products")
            Result.failure(e)
        }
    }
}
