package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.CheckoutCalculator
import com.example.core.CheckoutSummary
import com.example.core.ShippingAddressInput
import com.example.core.UiState
import com.example.core.toUserFriendlyFirestoreMessage
import com.example.data.MidtransCheckoutResult
import com.example.data.MidtransConfigStatus
import com.example.data.MidtransRepository
import com.example.data.OrderRepository
import com.example.data.ShopRepository
import com.example.data.UserRepository
import com.example.model.CartItem
import com.example.model.Order
import com.example.model.OrderStatus
import com.example.model.PaymentMethod
import com.example.model.PaymentStatus
import com.example.model.Product
import com.example.model.ProductSortOption
import com.example.model.ShippingMethod
import com.example.model.UserProfile
import com.example.model.WishlistItem
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ShopEvent {
    data class ShowMessage(val message: String) : ShopEvent
    data class OpenSnapUrl(val url: String, val orderId: String) : ShopEvent
    data class OrderPlaced(val orderId: String, val notice: String?) : ShopEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
class ShopViewModel(
    private val userRepository: UserRepository,
    private val shopRepository: ShopRepository,
    private val orderRepository: OrderRepository,
    private val midtransRepository: MidtransRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow<String?>(null)
    val selectedCategory: StateFlow<String?> = _selectedCategory.asStateFlow()

    private val _sortOption = MutableStateFlow(ProductSortOption.FEATURED)
    val sortOption: StateFlow<ProductSortOption> = _sortOption.asStateFlow()

    private val _inStockOnly = MutableStateFlow(false)
    val inStockOnly: StateFlow<Boolean> = _inStockOnly.asStateFlow()

    private val _promoCode = MutableStateFlow("")
    val promoCode: StateFlow<String> = _promoCode.asStateFlow()

    private val _shippingMethod = MutableStateFlow(ShippingMethod.STANDARD)
    val shippingMethod: StateFlow<ShippingMethod> = _shippingMethod.asStateFlow()

    private val _paymentMethod = MutableStateFlow(PaymentMethod.MIDTRANS_SNAP)
    val paymentMethod: StateFlow<PaymentMethod> = _paymentMethod.asStateFlow()

    private val _shippingAddress = MutableStateFlow(ShippingAddressInput())
    val shippingAddress: StateFlow<ShippingAddressInput> = _shippingAddress.asStateFlow()

    private val _isSubmittingOrder = MutableStateFlow(false)
    val isSubmittingOrder: StateFlow<Boolean> = _isSubmittingOrder.asStateFlow()

    private val _isMutatingAdmin = MutableStateFlow(false)
    val isMutatingAdmin: StateFlow<Boolean> = _isMutatingAdmin.asStateFlow()

    private val _events = MutableSharedFlow<ShopEvent>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    val midtransConfigStatus: MidtransConfigStatus = midtransRepository.getConfigStatus()

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        userRepository.observeUserProfile(currentUserId)
            .toUiState("Failed to load profile")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val catalogState: StateFlow<UiState<List<Product>>> =
        _isAdmin.flatMapLatest { admin ->
            shopRepository.observeCatalog(includeInactiveForAdmin = admin)
        }
            .toUiState("Failed to load product catalog")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val filteredCatalogState: StateFlow<UiState<List<Product>>> = combine(
        catalogState,
        _searchQuery,
        _selectedCategory,
        _sortOption,
        _inStockOnly
    ) { state, query, category, sort, inStock ->
        when (state) {
            is UiState.Loading -> UiState.Loading
            is UiState.Error -> state
            is UiState.Success -> {
                val trimmed = query.trim().lowercase()
                val filtered = state.data
                    .filter { product ->
                        val matchesCategory = category == null || product.category.equals(category, ignoreCase = true)
                        val matchesStock = !inStock || product.stock > 0L
                        val matchesQuery = trimmed.isEmpty() ||
                            product.name.lowercase().contains(trimmed) ||
                            product.description.lowercase().contains(trimmed) ||
                            product.category.lowercase().contains(trimmed)
                        matchesCategory && matchesStock && matchesQuery
                    }
                val sorted = when (sort) {
                    ProductSortOption.FEATURED -> filtered.sortedWith(
                        compareByDescending<Product> { it.featured }.thenByDescending { it.rating }
                    )
                    ProductSortOption.PRICE_LOW_HIGH -> filtered.sortedBy { it.priceIdr }
                    ProductSortOption.PRICE_HIGH_LOW -> filtered.sortedByDescending { it.priceIdr }
                    ProductSortOption.TOP_RATED -> filtered.sortedByDescending { it.rating }
                }
                UiState.Success(sorted)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val cartState: StateFlow<UiState<List<CartItem>>> =
        shopRepository.observeCart(currentUserId)
            .toUiState("Failed to load cart")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val wishlistState: StateFlow<UiState<List<WishlistItem>>> =
        shopRepository.observeWishlist(currentUserId)
            .toUiState("Failed to load wishlist")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val customerOrdersState: StateFlow<UiState<List<Order>>> =
        orderRepository.observeCustomerOrders(currentUserId)
            .toUiState("Failed to load your orders")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val adminOrdersState: StateFlow<UiState<List<Order>>> =
        _isAdmin.flatMapLatest { admin ->
            if (admin) {
                orderRepository.observeAllOrdersAsAdmin().toUiState("Failed to load store orders")
            } else {
                flowOf(UiState.Success(emptyList()))
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val checkoutSummary: StateFlow<CheckoutSummary> = combine(
        cartState,
        _shippingMethod,
        _promoCode
    ) { cartUi, shipping, promo ->
        val items = (cartUi as? UiState.Success)?.data ?: emptyList()
        CheckoutCalculator.calculate(items, shipping, promo)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        CheckoutCalculator.calculate(emptyList(), ShippingMethod.STANDARD, "")
    )

    init {
        viewModelScope.launch {
            val admin = userRepository.isCurrentUserAdmin()
            _isAdmin.value = admin
            userRepository.ensureUserProfileExists()
                .onSuccess { profile ->
                    if (_shippingAddress.value.recipientName.isBlank()) {
                        _shippingAddress.value = ShippingAddressInput(
                            recipientName = profile.displayName,
                            recipientPhone = profile.phone,
                            addressLine = profile.defaultAddress,
                            city = profile.defaultCity,
                            postalCode = profile.defaultPostalCode
                        )
                    }
                }
                .onFailure { err ->
                    Log.w(TAG, "Profile sync warning: ${err.message}")
                }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectCategory(category: String?) {
        _selectedCategory.value = category
    }

    fun selectSortOption(option: ProductSortOption) {
        _sortOption.value = option
    }

    fun toggleInStockOnly() {
        _inStockOnly.value = !_inStockOnly.value
    }

    fun updatePromoCode(code: String) {
        _promoCode.value = code
    }

    fun selectShippingMethod(method: ShippingMethod) {
        _shippingMethod.value = method
    }

    fun selectPaymentMethod(method: PaymentMethod) {
        _paymentMethod.value = method
    }

    fun updateShippingAddress(address: ShippingAddressInput) {
        _shippingAddress.value = address
    }

    fun addToCart(product: Product, quantity: Long = 1L) {
        viewModelScope.launch {
            shopRepository.addToCart(product, quantity)
                .onSuccess { _events.tryEmit(ShopEvent.ShowMessage("Added ${product.name} to bag")) }
                .onFailure { err ->
                    _events.tryEmit(ShopEvent.ShowMessage(err.toUserFriendlyFirestoreMessage("Could not add to bag")))
                }
        }
    }

    fun updateCartQuantity(productId: String, newQuantity: Long) {
        val products = (catalogState.value as? UiState.Success)?.data.orEmpty()
        val maxStock = products.firstOrNull { it.id == productId }?.stock ?: 99L
        viewModelScope.launch {
            shopRepository.updateCartQuantity(productId, newQuantity, maxStock)
                .onFailure { err ->
                    _events.tryEmit(ShopEvent.ShowMessage(err.toUserFriendlyFirestoreMessage("Failed to update quantity")))
                }
        }
    }

    fun removeFromCart(productId: String) {
        viewModelScope.launch {
            shopRepository.removeFromCart(productId)
                .onSuccess { _events.tryEmit(ShopEvent.ShowMessage("Item removed from bag")) }
                .onFailure { err ->
                    _events.tryEmit(ShopEvent.ShowMessage(err.toUserFriendlyFirestoreMessage("Could not remove item")))
                }
        }
    }

    fun toggleWishlist(product: Product) {
        val wishlist = (wishlistState.value as? UiState.Success)?.data.orEmpty()
        val isSaved = wishlist.any { it.productId == product.id }
        viewModelScope.launch {
            shopRepository.toggleWishlist(product, isSaved)
                .onSuccess { added ->
                    _events.tryEmit(
                        ShopEvent.ShowMessage(
                            if (added) "Saved ${product.name} to wishlist" else "Removed from wishlist"
                        )
                    )
                }
                .onFailure { err ->
                    _events.tryEmit(ShopEvent.ShowMessage(err.toUserFriendlyFirestoreMessage("Wishlist update failed")))
                }
        }
    }

    fun moveWishlistItemToCart(item: WishlistItem) {
        val products = (catalogState.value as? UiState.Success)?.data.orEmpty()
        val product = products.firstOrNull { it.id == item.productId }
        if (product == null) {
            _events.tryEmit(ShopEvent.ShowMessage("Product is no longer available."))
            return
        }
        addToCart(product, 1L)
    }

    fun removeWishlistItem(productId: String) {
        val dummyProduct = Product(id = productId)
        viewModelScope.launch {
            shopRepository.toggleWishlist(dummyProduct, currentlyWishlisted = true)
                .onFailure { err ->
                    _events.tryEmit(ShopEvent.ShowMessage(err.toUserFriendlyFirestoreMessage("Could not remove wishlist item")))
                }
        }
    }

    fun saveProfileDefaults(
        displayName: String,
        phone: String,
        address: String,
        city: String,
        postalCode: String
    ) {
        viewModelScope.launch {
            userRepository.updateShippingDefaults(displayName, phone, address, city, postalCode)
                .onSuccess {
                    _shippingAddress.value = ShippingAddressInput(
                        recipientName = displayName.trim(),
                        recipientPhone = phone.trim(),
                        addressLine = address.trim(),
                        city = city.trim(),
                        postalCode = postalCode.trim()
                    )
                    _events.tryEmit(ShopEvent.ShowMessage("Account shipping details saved"))
                }
                .onFailure { err ->
                    _events.tryEmit(ShopEvent.ShowMessage(err.toUserFriendlyFirestoreMessage("Failed to save profile")))
                }
        }
    }

    fun placeOrder() {
        val cartItems = (cartState.value as? UiState.Success)?.data.orEmpty()
        if (cartItems.isEmpty()) {
            _events.tryEmit(ShopEvent.ShowMessage("Your bag is empty."))
            return
        }
        val address = _shippingAddress.value
        val validation = CheckoutCalculator.validateShippingAddress(address)
        if (!validation.isValid) {
            _events.tryEmit(ShopEvent.ShowMessage(validation.errorMessage ?: "Invalid shipping address."))
            return
        }

        val productsMap = (catalogState.value as? UiState.Success)?.data.orEmpty().associateBy { it.id }
        val summary = checkoutSummary.value
        val shipping = _shippingMethod.value
        val payment = _paymentMethod.value

        viewModelScope.launch {
            _isSubmittingOrder.value = true
            val result = orderRepository.createOrderFromCart(
                cartItems = cartItems,
                productsById = productsMap,
                summary = summary,
                address = address,
                shippingMethod = shipping,
                paymentMethod = payment
            )
            result.onSuccess { order ->
                if (payment == PaymentMethod.COD) {
                    _isSubmittingOrder.value = false
                    _events.tryEmit(ShopEvent.OrderPlaced(order.id, "Order ${order.orderNumber} confirmed for Cash on Delivery."))
                } else {
                    when (val snap = midtransRepository.createSnapSession(order)) {
                        is MidtransCheckoutResult.SnapReady -> {
                            orderRepository.attachMidtransSession(
                                orderId = order.id,
                                token = snap.token,
                                redirectUrl = snap.redirectUrl
                            )
                            _isSubmittingOrder.value = false
                            _events.tryEmit(ShopEvent.OpenSnapUrl(snap.redirectUrl, order.id))
                        }
                        is MidtransCheckoutResult.ConfigRequired -> {
                            _isSubmittingOrder.value = false
                            _events.tryEmit(ShopEvent.OrderPlaced(order.id, snap.detail))
                        }
                        is MidtransCheckoutResult.Error -> {
                            _isSubmittingOrder.value = false
                            _events.tryEmit(ShopEvent.OrderPlaced(order.id, "Order created, Midtrans error: ${snap.message}"))
                        }
                    }
                }
            }.onFailure { err ->
                _isSubmittingOrder.value = false
                _events.tryEmit(ShopEvent.ShowMessage(err.toUserFriendlyFirestoreMessage("Checkout failed")))
            }
        }
    }

    fun launchOrRefreshMidtransPayment(order: Order) {
        viewModelScope.launch {
            if (order.midtransRedirectUrl.isNotBlank()) {
                _events.tryEmit(ShopEvent.OpenSnapUrl(order.midtransRedirectUrl, order.id))
                return@launch
            }
            when (val snap = midtransRepository.createSnapSession(order)) {
                is MidtransCheckoutResult.SnapReady -> {
                    orderRepository.attachMidtransSession(order.id, snap.token, snap.redirectUrl)
                    _events.tryEmit(ShopEvent.OpenSnapUrl(snap.redirectUrl, order.id))
                }
                is MidtransCheckoutResult.ConfigRequired -> {
                    _events.tryEmit(ShopEvent.ShowMessage(snap.detail))
                }
                is MidtransCheckoutResult.Error -> {
                    _events.tryEmit(ShopEvent.ShowMessage(snap.message))
                }
            }
        }
    }

    fun syncMidtransPaymentStatus(order: Order) {
        viewModelScope.launch {
            midtransRepository.checkPaymentStatus(order.orderNumber)
                .onSuccess { newStatus ->
                    orderRepository.attachMidtransSession(
                        orderId = order.id,
                        token = order.midtransToken,
                        redirectUrl = order.midtransRedirectUrl,
                        paymentStatus = newStatus
                    )
                    _events.tryEmit(ShopEvent.ShowMessage("Payment status synced: ${newStatus.label}"))
                }
                .onFailure { err ->
                    _events.tryEmit(ShopEvent.ShowMessage(err.localizedMessage ?: "Unable to verify payment status"))
                }
        }
    }

    fun cancelOrder(orderId: String) {
        viewModelScope.launch {
            orderRepository.cancelPendingOrder(orderId)
                .onSuccess { _events.tryEmit(ShopEvent.ShowMessage("Order cancelled")) }
                .onFailure { err ->
                    _events.tryEmit(ShopEvent.ShowMessage(err.toUserFriendlyFirestoreMessage("Cannot cancel order")))
                }
        }
    }

    // --- Admin Actions ---
    fun saveProductAsAdmin(product: Product, isNew: Boolean) {
        viewModelScope.launch {
            _isMutatingAdmin.value = true
            shopRepository.saveProductAsAdmin(product, isNew)
                .onSuccess {
                    _isMutatingAdmin.value = false
                    _events.tryEmit(ShopEvent.ShowMessage(if (isNew) "Product published" else "Product updated"))
                }
                .onFailure { err ->
                    _isMutatingAdmin.value = false
                    _events.tryEmit(ShopEvent.ShowMessage(err.toUserFriendlyFirestoreMessage("Product save failed")))
                }
        }
    }

    fun deleteProductAsAdmin(productId: String) {
        viewModelScope.launch {
            shopRepository.deleteProductAsAdmin(productId)
                .onSuccess { _events.tryEmit(ShopEvent.ShowMessage("Product deleted")) }
                .onFailure { err ->
                    _events.tryEmit(ShopEvent.ShowMessage(err.toUserFriendlyFirestoreMessage("Delete failed")))
                }
        }
    }

    fun seedStarterCatalogAsAdmin() {
        viewModelScope.launch {
            _isMutatingAdmin.value = true
            shopRepository.seedStarterCatalogAsAdmin()
                .onSuccess { count ->
                    _isMutatingAdmin.value = false
                    _events.tryEmit(ShopEvent.ShowMessage("Added $count starter products to Firestore"))
                }
                .onFailure { err ->
                    _isMutatingAdmin.value = false
                    _events.tryEmit(ShopEvent.ShowMessage(err.toUserFriendlyFirestoreMessage("Failed to seed catalog")))
                }
        }
    }

    fun updateOrderAsAdmin(
        orderId: String,
        orderStatus: OrderStatus,
        paymentStatus: PaymentStatus,
        trackingNumber: String
    ) {
        viewModelScope.launch {
            orderRepository.updateOrderAsAdmin(orderId, orderStatus, paymentStatus, trackingNumber)
                .onSuccess { _events.tryEmit(ShopEvent.ShowMessage("Order updated to ${orderStatus.label}")) }
                .onFailure { err ->
                    _events.tryEmit(ShopEvent.ShowMessage(err.toUserFriendlyFirestoreMessage("Order update failed")))
                }
        }
    }

    private fun <T> Flow<T>.toUiState(fallbackMessage: String): Flow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, fallbackMessage, rootError)
                emit(UiState.Error(rootError.toUserFriendlyFirestoreMessage(fallbackMessage)))
            }

    private companion object {
        const val TAG = "ShopViewModel"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
