package com.tarazara.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tarazara.app.inventory.InventoryMovementEntity
import com.tarazara.app.inventory.InventoryMovementSaveResult
import com.tarazara.app.inventory.InventoryMovementReverseResult
import com.tarazara.app.inventory.InventoryMovementType
import com.tarazara.app.inventory.effectiveSignedQuantity
import com.tarazara.app.ui.components.TarazaraOutlinedCard
import com.tarazara.app.ui.components.TarazaraPrimaryButton
import com.tarazara.app.ui.components.TarazaraSectionHeader
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
fun InventoryLedgerScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val viewModel = inventoryLedgerViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val stockItems = uiState.items
    val selectedItem = stockItems.firstOrNull { it.id == uiState.selectedItemId }
        ?: stockItems.firstOrNull()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var movementPendingReversal by remember { mutableStateOf<InventoryMovementEntity?>(null) }
    var itemMenuExpanded by rememberSaveable { mutableStateOf(false) }
    var typeMenuExpanded by rememberSaveable { mutableStateOf(false) }
    var typeName by rememberSaveable { mutableStateOf(InventoryMovementType.OPENING_IN.name) }
    var quantityText by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }

    val selectedType = InventoryMovementType.valueOf(typeName)

    LaunchedEffect(uiState.saveResult, uiState.reverseResult, uiState.actionFailed, uiState.loadFailed) {
        when (uiState.saveResult) {
            InventoryMovementSaveResult.SAVED -> {
                quantityText = ""
                note = ""
                snackbar.showSnackbar(context.getString(R.string.inventory_saved))
            }
            InventoryMovementSaveResult.NEGATIVE_STOCK ->
                snackbar.showSnackbar(context.getString(R.string.inventory_negative_stock))
            InventoryMovementSaveResult.INVALID_QUANTITY ->
                snackbar.showSnackbar(context.getString(R.string.inventory_invalid_quantity))
            InventoryMovementSaveResult.DUPLICATE_OPENING ->
                snackbar.showSnackbar(context.getString(R.string.inventory_duplicate_opening))
            InventoryMovementSaveResult.ITEM_NOT_FOUND,
            InventoryMovementSaveResult.ITEM_NOT_STOCK_TRACKED,
            InventoryMovementSaveResult.INVALID_REVERSAL_REQUEST ->
                snackbar.showSnackbar(context.getString(R.string.inventory_save_failed))
            null -> Unit
        }
        when (uiState.reverseResult) {
            InventoryMovementReverseResult.SAVED ->
                snackbar.showSnackbar(context.getString(R.string.inventory_reversal_saved))
            InventoryMovementReverseResult.ALREADY_REVERSED ->
                snackbar.showSnackbar(context.getString(R.string.inventory_already_reversed))
            InventoryMovementReverseResult.NEGATIVE_STOCK ->
                snackbar.showSnackbar(context.getString(R.string.inventory_reversal_negative_stock))
            InventoryMovementReverseResult.MOVEMENT_NOT_FOUND,
            InventoryMovementReverseResult.ITEM_NOT_STOCK_TRACKED,
            InventoryMovementReverseResult.CANNOT_REVERSE_REVERSAL,
            InventoryMovementReverseResult.INVALID_REVERSAL_REQUEST,
            InventoryMovementReverseResult.DUPLICATE_ID ->
                snackbar.showSnackbar(context.getString(R.string.inventory_reversal_failed))
            null -> Unit
        }
        if (uiState.actionFailed || uiState.loadFailed) {
            snackbar.showSnackbar(context.getString(R.string.inventory_save_failed))
        }
        if (uiState.saveResult != null || uiState.reverseResult != null || uiState.actionFailed) {
            viewModel.consumeFeedback()
        }
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(R.string.inventory_eyebrow),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    stringResource(R.string.inventory_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    stringResource(R.string.inventory_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (uiState.loadFailed) {
                TarazaraOutlinedCard {
                    TarazaraSectionHeader(
                        title = stringResource(R.string.inventory_load_failed_title),
                        subtitle = stringResource(R.string.inventory_load_failed_hint)
                    )
                    TarazaraPrimaryButton(
                        onClick = { viewModel.retryLoad() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.inventory_retry))
                    }
                }
            } else if (uiState.isLoading) {
                TarazaraOutlinedCard {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center
                    ) { CircularProgressIndicator() }
                }
            } else if (stockItems.isEmpty()) {
                TarazaraOutlinedCard {
                    TarazaraSectionHeader(
                        title = stringResource(R.string.inventory_empty_title),
                        subtitle = stringResource(R.string.inventory_empty_hint)
                    )
                }
            } else {
                TarazaraOutlinedCard {
                    TarazaraSectionHeader(
                        title = stringResource(R.string.inventory_current_stock),
                        subtitle = stringResource(R.string.inventory_current_stock_hint)
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth().clickable { itemMenuExpanded = true },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Text(
                                selectedItem?.name.orEmpty(),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                stringResource(R.string.inventory_change_item),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = itemMenuExpanded,
                        onDismissRequest = { itemMenuExpanded = false }
                    ) {
                        stockItems.forEach { item ->
                            DropdownMenuItem(
                                text = { Text(item.name) },
                                onClick = {
                                    viewModel.selectItem(item.id)
                                    itemMenuExpanded = false
                                }
                            )
                        }
                    }
                    Text(
                        formatQuantityMicros(uiState.stockMicros),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        selectedItem?.unit.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                TarazaraOutlinedCard {
                    TarazaraSectionHeader(
                        title = stringResource(R.string.inventory_new_movement),
                        subtitle = stringResource(R.string.inventory_new_movement_hint)
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth().clickable { typeMenuExpanded = true },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Text(
                                stringResource(R.string.inventory_movement_type),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                movementTypeLabel(selectedType),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = typeMenuExpanded,
                        onDismissRequest = { typeMenuExpanded = false }
                    ) {
                        InventoryMovementType.entries.forEach { type ->
                            DropdownMenuItem(
                                text = { Text(movementTypeLabel(type)) },
                                onClick = {
                                    typeName = type.name
                                    typeMenuExpanded = false
                                }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = quantityText,
                        onValueChange = { quantityText = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(stringResource(R.string.inventory_quantity)) },
                        placeholder = { Text(stringResource(R.string.inventory_quantity_hint)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.inventory_note)) },
                        minLines = 2
                    )
                    TarazaraPrimaryButton(
                        onClick = {
                            if (!uiState.isSaving) {
                                val quantity = parseQuantityMicrosOrNull(quantityText)
                                if (quantity == null) {
                                    scope.launch {
                                        snackbar.showSnackbar(context.getString(R.string.inventory_invalid_quantity))
                                    }
                                } else {
                                    viewModel.recordMovement(selectedType, quantity, note)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (uiState.isSaving) CircularProgressIndicator()
                        else Text(stringResource(R.string.inventory_save_movement))
                    }
                }

                TarazaraOutlinedCard {
                    TarazaraSectionHeader(
                        title = stringResource(R.string.inventory_history),
                        subtitle = stringResource(R.string.inventory_history_hint)
                    )
                    if (uiState.movements.isEmpty()) {
                        Text(
                            stringResource(R.string.inventory_history_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        uiState.movements.take(30).forEachIndexed { index, movement ->
                            if (index > 0) Spacer(Modifier.height(10.dp))
                            val movementType = runCatching {
                                InventoryMovementType.valueOf(movement.movementType)
                            }.getOrDefault(InventoryMovementType.ADJUSTMENT_IN)
                            val signed = movementType.effectiveSignedQuantity(
                                movement.quantityMicros,
                                movement.reversalOfMovementId != null
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(
                                    Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        movementTypeLabel(movementType),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        stringResource(
                                            R.string.inventory_movement_date,
                                            formatMovementDateTime(movement.occurredAtEpochMillis)
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (movement.sourceDocumentType != null || movement.sourceDocumentId != null) {
                                        Text(
                                            stringResource(
                                                R.string.inventory_source_reference,
                                                movement.sourceDocumentType.orEmpty(),
                                                movement.sourceDocumentId?.toString().orEmpty()
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (movement.reversalOfMovementId != null) {
                                        Text(
                                            stringResource(R.string.inventory_reversal),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.tertiary
                                        )
                                    }
                                    if (movement.note.isNotBlank()) {
                                        Text(
                                            movement.note,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                                    Text(
                                        formatQuantityMicros(signed),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (signed >= 0L) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (movement.reversalOfMovementId == null &&
                                        movement.id !in uiState.reversedMovementIds
                                    ) {
                                        TextButton(
                                            enabled = !uiState.isReversing,
                                            onClick = { movementPendingReversal = movement },
                                            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                                horizontal = 4.dp,
                                                vertical = 0.dp
                                            )
                                        ) {
                                            Text(stringResource(R.string.inventory_reverse_action))
                                        }
                                    } else if (movement.reversalOfMovementId == null) {
                                        Text(
                                            stringResource(R.string.inventory_already_reversed),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    movementPendingReversal?.let { movement ->
        AlertDialog(
            onDismissRequest = { if (!uiState.isReversing) movementPendingReversal = null },
            title = { Text(stringResource(R.string.inventory_reverse_title)) },
            text = { Text(stringResource(R.string.inventory_reverse_confirmation)) },
            confirmButton = {
                TextButton(
                    enabled = !uiState.isReversing,
                    onClick = {
                        viewModel.reverseMovement(
                            movementId = movement.id,
                            note = context.getString(R.string.inventory_reversal_note)
                        )
                        movementPendingReversal = null
                    }
                ) {
                    if (uiState.isReversing) CircularProgressIndicator()
                    else Text(stringResource(R.string.inventory_reverse_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !uiState.isReversing,
                    onClick = { movementPendingReversal = null }
                ) { Text(stringResource(R.string.common_back)) }
            }
        )
    }
}

@Composable
private fun movementTypeLabel(type: InventoryMovementType): String = when (type) {
    InventoryMovementType.OPENING_IN -> stringResource(R.string.inventory_type_opening)
    InventoryMovementType.PURCHASE_IN -> stringResource(R.string.inventory_type_purchase)
    InventoryMovementType.SALE_OUT -> stringResource(R.string.inventory_type_sale)
    InventoryMovementType.CUSTOMER_RETURN_IN -> stringResource(R.string.inventory_type_customer_return)
    InventoryMovementType.SUPPLIER_RETURN_OUT -> stringResource(R.string.inventory_type_supplier_return)
    InventoryMovementType.ADJUSTMENT_IN -> stringResource(R.string.inventory_type_adjustment_in)
    InventoryMovementType.ADJUSTMENT_OUT -> stringResource(R.string.inventory_type_adjustment_out)
}

internal fun parseQuantityMicrosOrNull(input: String): Long? = runCatching {
    val normalized = buildString {
        input.trim().forEach { char ->
            append(
                when (char) {
                    in '۰'..'۹' -> ('0'.code + char.code - '۰'.code).toChar()
                    in '٠'..'٩' -> ('0'.code + char.code - '٠'.code).toChar()
                    '٫', ',' -> '.'
                    else -> char
                }
            )
        }
    }
    val value = BigDecimal(normalized).setScale(6, RoundingMode.UNNECESSARY)
    val micros = value.movePointRight(6).longValueExact()
    micros.takeIf { it > 0L }
}.getOrNull()

private fun formatMovementDateTime(epochMillis: Long): String =
    DateFormat.getDateTimeInstance(
        DateFormat.MEDIUM,
        DateFormat.SHORT,
        Locale.forLanguageTag("fa-IR")
    ).format(Date(epochMillis))

private fun formatQuantityMicros(value: Long): String {
    val text = BigDecimal.valueOf(value, 6).stripTrailingZeros().toPlainString()
    return if (Locale.getDefault().language == "fa") {
        text.map { char ->
            if (char in '0'..'9') ('۰'.code + char.code - '0'.code).toChar() else char
        }.joinToString("")
    } else text
}
