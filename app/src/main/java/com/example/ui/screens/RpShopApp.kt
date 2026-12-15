package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.auth.signOut
import com.example.core.UiState
import com.example.data.MidtransRepository
import com.example.data.OrderRepository
import com.example.data.ShopRepository
import com.example.data.UserRepository
import com.example.ui.viewmodel.ShopEvent
import com.example.ui.viewmodel.ShopViewModel
import com.google.firebase.firestore.FirebaseFirestore

object RpShopRoutes {
    const val SHOP = "shop"
    const val WISHLIST = "wishlist"
    const val CART = "cart"
    const val ORDERS = "orders"
    const val PROFILE = "profile"
    const val PRODUCT_DETAIL = "product/{productId}"
    const val CHECKOUT = "checkout"
    const val ORDER_DETAIL = "order/{orderId}"
    const val ADMIN = "admin"

    fun productDetail(productId: String) = "product/$productId"
    fun orderDetail(orderId: String) = "order/$orderId"
}

private enum class TopNavTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    SHOP(RpShopRoutes.SHOP, R.string.nav_home, Icons.Rounded.Storefront, Icons.Outlined.Storefront),
    WISHLIST(RpShopRoutes.WISHLIST, R.string.nav_wishlist, Icons.Rounded.Favorite, Icons.Outlined.FavoriteBorder),
    CART(RpShopRoutes.CART, R.string.nav_cart, Icons.Rounded.ShoppingBag, Icons.Outlined.ShoppingBag),
    ORDERS(RpShopRoutes.ORDERS, R.string.nav_orders, Icons.Rounded.ReceiptLong, Icons.Outlined.ReceiptLong),
    PROFILE(RpShopRoutes.PROFILE, R.string.nav_profile, Icons.Rounded.Person, Icons.Outlined.Person)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RpShopMainApp(currentUserId: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: ShopViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                ShopViewModel(
                    userRepository = UserRepository(db),
                    shopRepository = ShopRepository(db),
                    orderRepository = OrderRepository(db),
                    midtransRepository = MidtransRepository(),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val snackbarHostState = remember { SnackbarHostState() }

    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val catalogState by viewModel.catalogState.collectAsStateWithLifecycle()
    val filteredCatalogState by viewModel.filteredCatalogState.collectAsStateWithLifecycle()
    val cartState by viewModel.cartState.collectAsStateWithLifecycle()
    val wishlistState by viewModel.wishlistState.collectAsStateWithLifecycle()
    val customerOrdersState by viewModel.customerOrdersState.collectAsStateWithLifecycle()
    val adminOrdersState by viewModel.adminOrdersState.collectAsStateWithLifecycle()
    val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()

    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val sortOption by viewModel.sortOption.collectAsStateWithLifecycle()
    val inStockOnly by viewModel.inStockOnly.collectAsStateWithLifecycle()

    val shippingAddress by viewModel.shippingAddress.collectAsStateWithLifecycle()
    val shippingMethod by viewModel.shippingMethod.collectAsStateWithLifecycle()
    val paymentMethod by viewModel.paymentMethod.collectAsStateWithLifecycle()
    val promoCode by viewModel.promoCode.collectAsStateWithLifecycle()
    val checkoutSummary by viewModel.checkoutSummary.collectAsStateWithLifecycle()
    val isSubmittingOrder by viewModel.isSubmittingOrder.collectAsStateWithLifecycle()
    val isMutatingAdmin by viewModel.isMutatingAdmin.collectAsStateWithLifecycle()

    val cartBadgeCount = (cartState as? UiState.Success)?.data?.sumOf { it.quantity }?.toInt() ?: 0
    val wishlistIds = (wishlistState as? UiState.Success)?.data?.map { it.productId }?.toSet() ?: emptySet()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is ShopEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                is ShopEvent.OrderPlaced -> {
                    navController.navigate(RpShopRoutes.orderDetail(event.orderId)) {
                        popUpTo(RpShopRoutes.SHOP)
                    }
                    if (!event.notice.isNullOrBlank()) {
                        snackbarHostState.showSnackbar(event.notice)
                    }
                }
                is ShopEvent.OpenSnapUrl -> {
                    navController.navigate(RpShopRoutes.orderDetail(event.orderId)) {
                        popUpTo(RpShopRoutes.SHOP)
                    }
                    try {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(event.url))
                        context.startActivity(intent)
                    } catch (_: Exception) {
                        snackbarHostState.showSnackbar("Open Midtrans URL: ${event.url}")
                    }
                }
            }
        }
    }

    val isTopLevelRoute = TopNavTab.entries.any { it.route == currentRoute }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                if (isTopLevelRoute) {
                    CenterAlignedTopAppBar(
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = MaterialTheme.shapes.extraSmall
                                ) {
                                    Text(
                                        text = "RP",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        },
                        actions = {
                            if (isAdmin) {
                                IconButton(
                                    onClick = { navController.navigate(RpShopRoutes.ADMIN) },
                                    modifier = Modifier.testTag("topbar_admin_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AdminPanelSettings,
                                        contentDescription = "Open Admin Console",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    )
                }
            },
            bottomBar = {
                if (isTopLevelRoute && !useRail) {
                    NavigationBar {
                        TopNavTab.entries.forEach { tab ->
                            val selected = currentRoute == tab.route
                            val labelText = stringResource(tab.labelRes)
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    if (tab == TopNavTab.CART && cartBadgeCount > 0) {
                                        BadgedBox(badge = { Badge { Text(cartBadgeCount.toString()) } }) {
                                            Icon(
                                                if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = labelText
                                            )
                                        }
                                    } else {
                                        Icon(
                                            if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = labelText
                                        )
                                    }
                                },
                                label = { Text(labelText) },
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isTopLevelRoute && useRail) {
                    NavigationRail {
                        Spacer(Modifier.size(12.dp))
                        TopNavTab.entries.forEach { tab ->
                            val selected = currentRoute == tab.route
                            val labelText = stringResource(tab.labelRes)
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    if (tab == TopNavTab.CART && cartBadgeCount > 0) {
                                        BadgedBox(badge = { Badge { Text(cartBadgeCount.toString()) } }) {
                                            Icon(
                                                if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = labelText
                                            )
                                        }
                                    } else {
                                        Icon(
                                            if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = labelText
                                        )
                                    }
                                },
                                label = { Text(labelText) }
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = RpShopRoutes.SHOP,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(RpShopRoutes.SHOP) {
                        HomeCatalogScreen(
                            catalogState = filteredCatalogState,
                            wishlistProductIds = wishlistIds,
                            searchQuery = searchQuery,
                            selectedCategory = selectedCategory,
                            sortOption = sortOption,
                            inStockOnly = inStockOnly,
                            isAdmin = isAdmin,
                            onSearchChange = viewModel::updateSearchQuery,
                            onCategorySelect = viewModel::selectCategory,
                            onSortSelect = viewModel::selectSortOption,
                            onToggleInStock = viewModel::toggleInStockOnly,
                            onProductClick = { productId ->
                                navController.navigate(RpShopRoutes.productDetail(productId))
                            },
                            onAddToCart = { product -> viewModel.addToCart(product, 1L) },
                            onToggleWishlist = viewModel::toggleWishlist,
                            onSeedCatalog = viewModel::seedStarterCatalogAsAdmin
                        )
                    }

                    composable(RpShopRoutes.WISHLIST) {
                        WishlistScreen(
                            wishlistState = wishlistState,
                            onOpenProduct = { productId ->
                                navController.navigate(RpShopRoutes.productDetail(productId))
                            },
                            onMoveToCart = viewModel::moveWishlistItemToCart,
                            onRemoveWishlist = viewModel::removeWishlistItem,
                            onExploreCatalog = { navController.navigate(RpShopRoutes.SHOP) }
                        )
                    }

                    composable(RpShopRoutes.CART) {
                        CartScreen(
                            cartState = cartState,
                            onOpenProduct = { productId ->
                                navController.navigate(RpShopRoutes.productDetail(productId))
                            },
                            onUpdateQuantity = viewModel::updateCartQuantity,
                            onRemoveItem = viewModel::removeFromCart,
                            onProceedToCheckout = { navController.navigate(RpShopRoutes.CHECKOUT) },
                            onExploreCatalog = { navController.navigate(RpShopRoutes.SHOP) }
                        )
                    }

                    composable(RpShopRoutes.ORDERS) {
                        OrdersListScreen(
                            ordersState = customerOrdersState,
                            onOrderClick = { orderId ->
                                navController.navigate(RpShopRoutes.orderDetail(orderId))
                            },
                            onExploreCatalog = { navController.navigate(RpShopRoutes.SHOP) }
                        )
                    }

                    composable(RpShopRoutes.PROFILE) {
                        ProfileScreen(
                            profileState = profileState,
                            isAdmin = isAdmin,
                            midtransConfigStatus = viewModel.midtransConfigStatus,
                            onSaveDefaults = viewModel::saveProfileDefaults,
                            onOpenAdminConsole = { navController.navigate(RpShopRoutes.ADMIN) },
                            onSignOut = {
                                signOut(
                                    credentialManager = credentialManager,
                                    scope = scope
                                )
                            }
                        )
                    }

                    composable(
                        route = RpShopRoutes.PRODUCT_DETAIL,
                        arguments = listOf(navArgument("productId") { type = NavType.StringType })
                    ) { entry ->
                        val productId = entry.arguments?.getString("productId").orEmpty()
                        val product = (catalogState as? UiState.Success)?.data?.firstOrNull { it.id == productId }
                        ProductDetailScreen(
                            product = product,
                            isWishlisted = productId in wishlistIds,
                            onBack = { navController.popBackStack() },
                            onAddToCart = { p, qty -> viewModel.addToCart(p, qty) },
                            onToggleWishlist = viewModel::toggleWishlist
                        )
                    }

                    composable(RpShopRoutes.CHECKOUT) {
                        CheckoutScreen(
                            address = shippingAddress,
                            shippingMethod = shippingMethod,
                            paymentMethod = paymentMethod,
                            promoCode = promoCode,
                            summary = checkoutSummary,
                            midtransConfigStatus = viewModel.midtransConfigStatus,
                            isSubmitting = isSubmittingOrder,
                            onAddressChange = viewModel::updateShippingAddress,
                            onShippingMethodSelect = viewModel::selectShippingMethod,
                            onPaymentMethodSelect = viewModel::selectPaymentMethod,
                            onPromoCodeChange = viewModel::updatePromoCode,
                            onPlaceOrder = viewModel::placeOrder,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(
                        route = RpShopRoutes.ORDER_DETAIL,
                        arguments = listOf(navArgument("orderId") { type = NavType.StringType })
                    ) { entry ->
                        val orderId = entry.arguments?.getString("orderId").orEmpty()
                        val customerOrders = (customerOrdersState as? UiState.Success)?.data.orEmpty()
                        val adminOrders = (adminOrdersState as? UiState.Success)?.data.orEmpty()
                        val order = customerOrders.firstOrNull { it.id == orderId }
                            ?: adminOrders.firstOrNull { it.id == orderId }
                        OrderDetailScreen(
                            order = order,
                            onBack = { navController.popBackStack() },
                            onPayWithMidtrans = viewModel::launchOrRefreshMidtransPayment,
                            onSyncPaymentStatus = viewModel::syncMidtransPaymentStatus,
                            onCancelOrder = viewModel::cancelOrder
                        )
                    }

                    composable(RpShopRoutes.ADMIN) {
                        AdminDashboardScreen(
                            isAdmin = isAdmin,
                            catalogState = catalogState,
                            adminOrdersState = adminOrdersState,
                            isMutating = isMutatingAdmin,
                            onSaveProduct = viewModel::saveProductAsAdmin,
                            onDeleteProduct = viewModel::deleteProductAsAdmin,
                            onSeedCatalog = viewModel::seedStarterCatalogAsAdmin,
                            onUpdateOrder = viewModel::updateOrderAsAdmin,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
