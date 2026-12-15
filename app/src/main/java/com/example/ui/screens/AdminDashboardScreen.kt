package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.CurrencyFormatter
import com.example.core.UiState
import com.example.model.Order
import com.example.model.OrderStatus
import com.example.model.PaymentStatus
import com.example.model.Product
import com.example.model.ProductCategory
import com.example.ui.components.OrderStatusChip
import com.example.ui.components.PaymentStatusChip
import com.example.ui.components.ProductImage
import com.example.ui.components.StateErrorView
import com.example.ui.components.StateLoadingView
import com.example.ui.theme.BrandRose

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(
    isAdmin: Boolean,
    catalogState: UiState<List<Product>>,
    adminOrdersState: UiState<List<Order>>,
    isMutating: Boolean,
    onSaveProduct: (Product, Boolean) -> Unit,
    onDeleteProduct: (String) -> Unit,
    onSeedCatalog: () -> Unit,
    onUpdateOrder: (String, OrderStatus, PaymentStatus, String) -> Unit,
    onBack: () -> Unit
) {
    if (!isAdmin) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Admin Console") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    }
                )
            }
        ) { padding ->
            StateErrorView(
                message = "Admin privileges are required to access this console.",
                modifier = Modifier.padding(padding)
            )
        }
        return
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var editingProduct by remember { mutableStateOf<Product?>(null) }
    var showProductDialog by remember { mutableStateOf(false) }

    val products = (catalogState as? UiState.Success)?.data.orEmpty()
    val orders = (adminOrdersState as? UiState.Success)?.data.orEmpty()
    val revenue = orders.filter { it.paymentStatus == PaymentStatus.PAID.name }.sumOf { it.totalIdr }
    val pendingOrdersCount = orders.count {
        it.orderStatus == OrderStatus.PENDING.name || it.orderStatus == OrderStatus.PROCESSING.name
    }
    val lowStockCount = products.count { it.stock <= 5L }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("RP SHOP Admin") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(
                        onClick = onSeedCatalog,
                        enabled = !isMutating,
                        modifier = Modifier.testTag("admin_seed_catalog_button")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Seed")
                    }
                }
            )
        },
        floatingActionButton = {
            if (selectedTab == 0) {
                FloatingActionButton(
                    onClick = {
                        editingProduct = null
                        showProductDialog = true
                    },
                    modifier = Modifier.testTag("admin_add_product_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add product")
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
                    .fillMaxSize()
                    .widthIn(max = 820.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiMiniCard("Revenue", CurrencyFormatter.formatIdr(revenue), Modifier.weight(1f))
                    KpiMiniCard("Active Orders", pendingOrdersCount.toString(), Modifier.weight(1f))
                    KpiMiniCard("Low Stock", lowStockCount.toString(), Modifier.weight(1f))
                }

                TabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Products (${products.size})") }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Orders (${orders.size})") }
                    )
                }

                when (selectedTab) {
                    0 -> when (catalogState) {
                        is UiState.Loading -> StateLoadingView("Loading products...")
                        is UiState.Error -> StateErrorView(catalogState.message)
                        is UiState.Success -> LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(products, key = { it.id }) { product ->
                                Card(
                                    shape = MaterialTheme.shapes.medium,
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        ProductImage(
                                            imageUrl = product.imageUrl,
                                            contentDescription = product.name,
                                            modifier = Modifier
                                                .size(64.dp)
                                                .clip(MaterialTheme.shapes.small)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(product.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Text(
                                                "${product.category} • Stock: ${product.stock} • ${if (product.active) "Active" else "Hidden"}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                CurrencyFormatter.formatIdr(product.priceIdr),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        IconButton(onClick = {
                                            editingProduct = product
                                            showProductDialog = true
                                        }) {
                                            Icon(Icons.Rounded.Edit, contentDescription = "Edit product")
                                        }
                                        IconButton(onClick = { onDeleteProduct(product.id) }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete product", tint = BrandRose)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> when (adminOrdersState) {
                        is UiState.Loading -> StateLoadingView("Loading store orders...")
                        is UiState.Error -> StateErrorView(adminOrdersState.message)
                        is UiState.Success -> LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(orders, key = { it.id }) { order ->
                                AdminOrderCard(
                                    order = order,
                                    onUpdate = { orderStatus, paymentStatus, tracking ->
                                        onUpdateOrder(order.id, orderStatus, paymentStatus, tracking)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showProductDialog) {
        AdminProductEditorDialog(
            initial = editingProduct,
            onDismiss = { showProductDialog = false },
            onConfirm = { product, isNew ->
                onSaveProduct(product, isNew)
                showProductDialog = false
            }
        )
    }
}

@Composable
private fun KpiMiniCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun AdminOrderCard(
    order: Order,
    onUpdate: (OrderStatus, PaymentStatus, String) -> Unit
) {
    var selectedStatus by remember(order.id, order.orderStatus) {
        mutableStateOf(OrderStatus.fromRaw(order.orderStatus))
    }
    var selectedPayment by remember(order.id, order.paymentStatus) {
        mutableStateOf(PaymentStatus.fromRaw(order.paymentStatus))
    }
    var tracking by remember(order.id, order.trackingNumber) {
        mutableStateOf(order.trackingNumber)
    }
    var showOrderMenu by remember { mutableStateOf(false) }
    var showPaymentMenu by remember { mutableStateOf(false) }

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(order.orderNumber, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("${order.recipientName} • ${order.shippingCity}", style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    CurrencyFormatter.formatIdr(order.totalIdr),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    OutlinedButton(onClick = { showOrderMenu = true }) {
                        OrderStatusChip(status = selectedStatus)
                    }
                    DropdownMenu(expanded = showOrderMenu, onDismissRequest = { showOrderMenu = false }) {
                        OrderStatus.entries.forEach { st ->
                            DropdownMenuItem(
                                text = { Text(st.label) },
                                onClick = {
                                    selectedStatus = st
                                    showOrderMenu = false
                                }
                            )
                        }
                    }
                }
                Box {
                    OutlinedButton(onClick = { showPaymentMenu = true }) {
                        PaymentStatusChip(status = selectedPayment)
                    }
                    DropdownMenu(expanded = showPaymentMenu, onDismissRequest = { showPaymentMenu = false }) {
                        PaymentStatus.entries.forEach { pay ->
                            DropdownMenuItem(
                                text = { Text(pay.label) },
                                onClick = {
                                    selectedPayment = pay
                                    showPaymentMenu = false
                                }
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = tracking,
                onValueChange = { tracking = it },
                label = { Text("Tracking / Resi Number") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = { onUpdate(selectedStatus, selectedPayment, tracking) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save Order Update")
            }
        }
    }
}

@Composable
private fun AdminProductEditorDialog(
    initial: Product?,
    onDismiss: () -> Unit,
    onConfirm: (Product, Boolean) -> Unit
) {
    val isNew = initial == null
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var description by remember { mutableStateOf(initial?.description.orEmpty()) }
    var category by remember { mutableStateOf(ProductCategory.fromRaw(initial?.category.orEmpty())) }
    var priceText by remember { mutableStateOf(initial?.priceIdr?.toString() ?: "") }
    var originalPriceText by remember { mutableStateOf(initial?.originalPriceIdr?.toString() ?: "0") }
    var stockText by remember { mutableStateOf(initial?.stock?.toString() ?: "10") }
    var imageUrl by remember { mutableStateOf(initial?.imageUrl.orEmpty()) }
    var featured by remember { mutableStateOf(initial?.featured ?: false) }
    var active by remember { mutableStateOf(initial?.active ?: true) }
    var showCatMenu by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "New RP SHOP Product" else "Edit Product") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Product Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Box {
                    OutlinedButton(onClick = { showCatMenu = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Category: ${category.label}")
                    }
                    DropdownMenu(expanded = showCatMenu, onDismissRequest = { showCatMenu = false }) {
                        ProductCategory.entries.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(cat.label) },
                                onClick = {
                                    category = cat
                                    showCatMenu = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Price (IDR)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = originalPriceText,
                    onValueChange = { originalPriceText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Compare-At Price (IDR, optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = stockText,
                    onValueChange = { stockText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Stock") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = imageUrl,
                    onValueChange = { imageUrl = it },
                    label = { Text("Image URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Featured")
                    Switch(checked = featured, onCheckedChange = { featured = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Active (Visible in Store)")
                    Switch(checked = active, onCheckedChange = { active = it })
                }
                if (errorText != null) {
                    Text(errorText.orEmpty(), color = BrandRose, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val price = priceText.toLongOrNull() ?: 0L
                val orig = originalPriceText.toLongOrNull() ?: 0L
                val stock = stockText.toLongOrNull() ?: -1L
                when {
                    name.trim().length < 2 -> errorText = "Name must be at least 2 characters."
                    price < 1000L -> errorText = "Price must be at least Rp 1.000."
                    stock < 0L -> errorText = "Stock cannot be negative."
                    else -> {
                        val product = (initial ?: Product()).copy(
                            name = name.trim(),
                            description = description.trim(),
                            category = category.label,
                            priceIdr = price,
                            originalPriceIdr = orig,
                            stock = stock,
                            imageUrl = imageUrl.trim(),
                            featured = featured,
                            active = active
                        )
                        onConfirm(product, isNew)
                    }
                }
            }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
