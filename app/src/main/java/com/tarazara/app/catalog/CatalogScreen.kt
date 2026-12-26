package com.tarazara.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import com.tarazara.app.catalog.CatalogItem
import com.tarazara.app.catalog.CatalogItemDraft
import com.tarazara.app.catalog.CatalogItemType
import com.tarazara.app.catalog.CatalogSaveResult
import com.tarazara.app.catalog.validateCatalogItemDraft
import com.tarazara.app.catalog.CatalogRepository
import com.tarazara.app.data.TarazaraDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.UUID
import com.tarazara.app.ui.components.TarazaraAmountField
import com.tarazara.app.ui.components.TarazaraOutlinedCard
import com.tarazara.app.ui.components.TarazaraPrimaryButton
import com.tarazara.app.ui.components.TarazaraSecondaryButton
import com.tarazara.app.ui.components.TarazaraSectionHeader
import com.tarazara.app.ui.components.TarazaraStatusPill

private enum class CatalogFilter { ALL, PRODUCTS, SERVICES }

@Composable
fun TarazaraCatalogApp(onFormVisibilityChanged: (Boolean) -> Unit = {}) {
    val context = LocalContext.current
    val repository = remember(context) {
        CatalogRepository(
            TarazaraDatabase.getInstance(context).catalogItemDao(),
            TarazaraDatabase.getInstance(context).catalogOptionDao()
        )
    }
    val catalogItems by repository.observeItems().collectAsState(initial = emptyList())
    val categories by repository.observeCategories().collectAsState(initial = emptyList())
    val units by repository.observeUnits().collectAsState(initial = emptyList())
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var showForm by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(showForm) { onFormVisibilityChanged(showForm) }
    var editingItemId by rememberSaveable { mutableStateOf<Long?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val editingItem = catalogItems.firstOrNull { it.id == editingItemId }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { contentPadding ->
        if (showForm) {
            CatalogItemFormScreen(
                modifier = Modifier.padding(contentPadding),
                initialItem = editingItem,
                categories = categories,
                units = units,
                onBack = {
                    showForm = false
                    editingItemId = null
                },
                onSave = { item ->
                    coroutineScope.launch {
                        try {
                            when (repository.save(item)) {
                                CatalogSaveResult.SAVED -> {
                                    showForm = false
                                    editingItemId = null
                                }
                                CatalogSaveResult.DUPLICATE_SKU -> snackbarHostState.showSnackbar(
                                    context.getString(R.string.catalog_duplicate_sku)
                                )
                                CatalogSaveResult.DUPLICATE_BARCODE -> snackbarHostState.showSnackbar(
                                    context.getString(R.string.catalog_duplicate_barcode)
                                )
                                CatalogSaveResult.DUPLICATE_SKU_AND_BARCODE -> snackbarHostState.showSnackbar(
                                    context.getString(R.string.catalog_duplicate_sku_and_barcode)
                                )
                            }
                        } catch (error: Exception) {
                            if (error is CancellationException) throw error
                            snackbarHostState.showSnackbar(
                                context.getString(R.string.catalog_save_failed)
                            )
                        }
                    }
                }
            )
        } else {
            CatalogListScreen(
                modifier = Modifier.padding(contentPadding),
                items = catalogItems,
                searchQuery = searchQuery,
                onSearchChange = { searchQuery = it },
                onAddItem = {
                    editingItemId = null
                    showForm = true
                },
                onEditItem = { item ->
                    editingItemId = item.id
                    showForm = true
                }
            )
        }
    }
}

@Composable
private fun CatalogListScreen(
    modifier: Modifier = Modifier,
    items: List<CatalogItem>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onAddItem: () -> Unit,
    onEditItem: (CatalogItem) -> Unit
) {
    var selectedFilter by rememberSaveable { mutableStateOf(CatalogFilter.ALL.name) }
    val filter = CatalogFilter.valueOf(selectedFilter)
    val visibleItems = items.filter { item ->
        val matchesSearch = searchQuery.isBlank() ||
            item.name.contains(searchQuery, ignoreCase = true) ||
            item.sku.contains(searchQuery, ignoreCase = true) ||
            item.barcode.contains(searchQuery, ignoreCase = true)
        val matchesFilter = when (filter) {
            CatalogFilter.ALL -> true
            CatalogFilter.PRODUCTS -> item.type != CatalogItemType.SERVICE
            CatalogFilter.SERVICES -> item.type == CatalogItemType.SERVICE
        }
        matchesSearch && matchesFilter
    }

    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(stringResource(R.string.catalog_eyebrow),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.catalog_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground)
                Text(stringResource(R.string.catalog_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box(
                modifier = Modifier.size(48.dp).background(
                    MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(15.dp)
                ),
                contentAlignment = Alignment.Center
            ) {
                Text("ت", color = MaterialTheme.colorScheme.onPrimaryContainer,
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
        }

        TarazaraPrimaryButton(onClick = onAddItem, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.catalog_add_item))
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(15.dp),
            label = { Text(stringResource(R.string.catalog_search)) },
            placeholder = { Text(stringResource(R.string.catalog_search_hint)) }
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CatalogFilter.entries.forEach { option ->
                FilterChip(
                    selected = filter == option,
                    onClick = { selectedFilter = option.name },
                    label = {
                        Text(
                            when (option) {
                                CatalogFilter.ALL -> stringResource(R.string.catalog_filter_all)
                                CatalogFilter.PRODUCTS -> stringResource(R.string.catalog_filter_products)
                                CatalogFilter.SERVICES -> stringResource(R.string.catalog_filter_services)
                            }
                        )
                    }
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SummaryTile(Modifier.weight(1f), items.size.toString(), stringResource(R.string.catalog_total))
            SummaryTile(Modifier.weight(1f), items.count { it.type == CatalogItemType.SERVICE }.toString(),
                stringResource(R.string.catalog_service_count))
            SummaryTile(Modifier.weight(1f), items.count { it.type != CatalogItemType.SERVICE }.toString(),
                stringResource(R.string.catalog_product_count))
        }

        TarazaraSectionHeader(
            title = stringResource(R.string.catalog_items_heading),
            subtitle = stringResource(R.string.catalog_items_count, visibleItems.size)
        )

        if (visibleItems.isEmpty()) {
            EmptyCatalogState(
                isSearch = searchQuery.isNotBlank(),
                onAddItem = onAddItem,
                modifier = Modifier.weight(1f)
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(visibleItems, key = { it.id }) { item ->
                    CatalogItemCard(item = item, onEdit = { onEditItem(item) })
                }
                item { Spacer(Modifier.height(10.dp)) }
            }
        }

        Text(
            stringResource(R.string.catalog_session_notice),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
        )
    }
}

@Composable
private fun SummaryTile(modifier: Modifier, value: String, label: String) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(value, style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun EmptyCatalogState(
    isSearch: Boolean,
    onAddItem: () -> Unit,
    modifier: Modifier = Modifier
) {
    TarazaraOutlinedCard(modifier = modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().padding(vertical = 18.dp), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier.size(58.dp).background(
                        MaterialTheme.colorScheme.surfaceVariant, CircleShape
                    ),
                    contentAlignment = Alignment.Center
                ) {
                    Text("＋", style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.primary)
                }
                Text(
                    if (isSearch) stringResource(R.string.catalog_no_results)
                    else stringResource(R.string.catalog_empty_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    if (isSearch) stringResource(R.string.catalog_no_results_hint)
                    else stringResource(R.string.catalog_empty_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!isSearch) {
                    TarazaraSecondaryButton(onClick = onAddItem) {
                        Text(stringResource(R.string.catalog_add_first))
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogItemCard(item: CatalogItem, onEdit: () -> Unit) {
    TarazaraOutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(item.name, style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                Text(
                    when (item.type) {
                        CatalogItemType.STOCK_TRACKED -> stringResource(R.string.item_type_stock)
                        CatalogItemType.NON_STOCK -> stringResource(R.string.item_type_non_stock)
                        CatalogItemType.SERVICE -> stringResource(R.string.item_type_service)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TarazaraStatusPill(
                text = if (item.isActive) stringResource(R.string.common_active)
                else stringResource(R.string.common_inactive)
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.item_sale_price),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(item.salePrice.toString(), style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
            if (item.sku.isNotBlank()) {
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(R.string.item_sku),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(item.sku, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface)
                }
            }
            TarazaraSecondaryButton(onClick = onEdit) {
                Text(stringResource(R.string.common_edit))
            }
        }
    }
}

@Composable
private fun CatalogItemFormScreen(
    modifier: Modifier = Modifier,
    initialItem: CatalogItem? = null,
    categories: List<String> = emptyList(),
    units: List<String> = emptyList(),
    onBack: () -> Unit,
    onSave: (CatalogItem) -> Unit
) {
    var name by rememberSaveable(initialItem?.id) { mutableStateOf(initialItem?.name.orEmpty()) }
    var typeName by rememberSaveable(initialItem?.id) {
        mutableStateOf((initialItem?.type ?: CatalogItemType.STOCK_TRACKED).name)
    }
    var category by rememberSaveable(initialItem?.id) { mutableStateOf(initialItem?.category.orEmpty()) }
    var sku by rememberSaveable(initialItem?.id) { mutableStateOf(initialItem?.sku.orEmpty()) }
    var barcode by rememberSaveable(initialItem?.id) { mutableStateOf(initialItem?.barcode.orEmpty()) }
    var unit by rememberSaveable(initialItem?.id) { mutableStateOf(initialItem?.unit.orEmpty()) }
    var purchasePrice by rememberSaveable(initialItem?.id) {
        mutableStateOf(initialItem?.purchasePrice?.toString().orEmpty())
    }
    var salePrice by rememberSaveable(initialItem?.id) {
        mutableStateOf(initialItem?.salePrice?.toString().orEmpty())
    }
    var minimumStock by rememberSaveable(initialItem?.id) {
        mutableStateOf(initialItem?.minimumStockAlert?.toString().orEmpty())
    }
    var isActive by rememberSaveable(initialItem?.id) { mutableStateOf(initialItem?.isActive ?: true) }
    var submitted by rememberSaveable(initialItem?.id) { mutableStateOf(false) }

    val type = CatalogItemType.valueOf(typeName)
    val draft = CatalogItemDraft(
        name = name,
        type = type,
        purchasePrice = purchasePrice.takeIf { it.isNotBlank() }?.toLongOrNull(),
        salePrice = salePrice.takeIf { it.isNotBlank() }?.toLongOrNull(),
        minimumStockAlert = if (type == CatalogItemType.STOCK_TRACKED) {
            minimumStock.takeIf { it.isNotBlank() }?.toLongOrNull()
        } else null
    )
    val errors = validateCatalogItemDraft(draft)
    val nameError = submitted && name.isBlank()
    val saleError = submitted && (salePrice.isBlank() || salePrice.toLongOrNull() == null)

    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TarazaraSecondaryButton(onClick = onBack) { Text(stringResource(R.string.common_back)) }
            Spacer(Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.item_form_eyebrow),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary)
                Text(
                    if (initialItem == null) stringResource(R.string.item_form_title)
                    else stringResource(R.string.item_form_edit_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Bold)
            }
        }

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                TarazaraOutlinedCard {
                    TarazaraSectionHeader(
                        title = stringResource(R.string.item_type_heading),
                        subtitle = stringResource(R.string.item_type_subtitle)
                    )
                    TypeChoice(type == CatalogItemType.STOCK_TRACKED,
                        stringResource(R.string.item_type_stock),
                        stringResource(R.string.item_type_stock_hint)) {
                        typeName = CatalogItemType.STOCK_TRACKED.name
                    }
                    TypeChoice(type == CatalogItemType.NON_STOCK,
                        stringResource(R.string.item_type_non_stock),
                        stringResource(R.string.item_type_non_stock_hint)) {
                        typeName = CatalogItemType.NON_STOCK.name
                        minimumStock = ""
                    }
                    TypeChoice(type == CatalogItemType.SERVICE,
                        stringResource(R.string.item_type_service),
                        stringResource(R.string.item_type_service_hint)) {
                        typeName = CatalogItemType.SERVICE.name
                        minimumStock = ""
                    }
                }
            }
            item {
                TarazaraOutlinedCard {
                    TarazaraSectionHeader(title = stringResource(R.string.item_basic_info))
                    OutlinedTextField(
                        value = name, onValueChange = { name = it },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        isError = nameError,
                        label = { Text(stringResource(R.string.item_name_required)) },
                        supportingText = if (nameError) ({ Text(stringResource(R.string.validation_name_required)) }) else null
                    )
                    CatalogOptionField(
                        value = category,
                        onValueChange = { category = it },
                        label = stringResource(R.string.item_category),
                        options = categories,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(value = sku, onValueChange = { sku = it },
                            modifier = Modifier.weight(1f), singleLine = true,
                            label = { Text(stringResource(R.string.item_sku)) })
                        CatalogOptionField(
                            value = unit,
                            onValueChange = { unit = it },
                            label = stringResource(R.string.item_unit),
                            options = units,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = barcode, onValueChange = { barcode = it },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text(stringResource(R.string.item_barcode)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
            }
            item {
                TarazaraOutlinedCard {
                    TarazaraSectionHeader(
                        title = stringResource(R.string.item_pricing_heading),
                        subtitle = stringResource(R.string.item_pricing_hint)
                    )
                    TarazaraAmountField(
                        value = purchasePrice, onValueChange = { purchasePrice = it },
                        label = stringResource(R.string.item_purchase_price),
                        currencyLabel = stringResource(R.string.currency_unit)
                    )
                    TarazaraAmountField(
                        value = salePrice, onValueChange = { salePrice = it },
                        label = stringResource(R.string.item_sale_price_required),
                        currencyLabel = stringResource(R.string.currency_unit),
                        isError = saleError,
                        supportingText = if (saleError) stringResource(R.string.validation_sale_price_required) else null
                    )
                }
            }
            if (type == CatalogItemType.STOCK_TRACKED) {
                item {
                    TarazaraOutlinedCard {
                        TarazaraSectionHeader(
                            title = stringResource(R.string.item_inventory_heading),
                            subtitle = stringResource(R.string.item_inventory_hint)
                        )
                        OutlinedTextField(
                            value = minimumStock,
                            onValueChange = { entered -> minimumStock = entered.filter { it.isDigit() }.take(12) },
                            modifier = Modifier.fillMaxWidth(), singleLine = true,
                            label = { Text(stringResource(R.string.item_minimum_stock)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        Text(stringResource(R.string.item_inventory_ledger_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item {
                TarazaraOutlinedCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.item_status_heading),
                                style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(R.string.item_status_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = isActive, onCheckedChange = { isActive = it })
                    }
                }
            }
        }

        TarazaraPrimaryButton(
            onClick = {
                submitted = true
                if (errors.isEmpty() && salePrice.toLongOrNull() != null) {
                    onSave(
                        CatalogItem(
                            id = initialItem?.id ?: (UUID.randomUUID().mostSignificantBits and Long.MAX_VALUE),
                            name = name.trim(),
                            type = type,
                            category = category.trim(),
                            sku = sku.trim(),
                            barcode = barcode.trim(),
                            unit = unit.trim(),
                            purchasePrice = purchasePrice.toLongOrNull(),
                            salePrice = salePrice.toLong(),
                            minimumStockAlert = if (type == CatalogItemType.STOCK_TRACKED)
                                minimumStock.toLongOrNull() else null,
                            isActive = isActive
                        )
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                if (initialItem == null) stringResource(R.string.item_save)
                else stringResource(R.string.item_update)
            )
        }
    }
}

@Composable
private fun TypeChoice(
    selected: Boolean,
    title: String,
    description: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            if (selected) 1.5.dp else 1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        )
    ) {
        Row(modifier = Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(10.dp).background(
                    if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outline,
                    CircleShape
                )
            )
            Spacer(Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                Text(description, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}


@Composable
private fun CatalogOptionField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    options: List<String>,
    modifier: Modifier = Modifier
) {
    var expanded by rememberSaveable(label) { mutableStateOf(false) }
    Box(modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = {
                onValueChange(it)
                expanded = true
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(label) },
            trailingIcon = {
                Text(
                    text = "⌄",
                    modifier = Modifier.clickable { expanded = !expanded }.padding(8.dp),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        )
        DropdownMenu(
            expanded = expanded && options.isNotEmpty(),
            onDismissRequest = { expanded = false }
        ) {
            options.filter { it.contains(value, ignoreCase = true) || value.isBlank() }
                .forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option) },
                        onClick = {
                            onValueChange(option)
                            expanded = false
                        }
                    )
                }
        }
    }
}
