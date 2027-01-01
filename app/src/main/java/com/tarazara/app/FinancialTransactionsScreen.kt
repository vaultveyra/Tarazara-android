package com.tarazara.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.tarazara.app.contacts.ContactRole
import com.tarazara.app.data.TarazaraDatabase
import com.tarazara.app.finance.FinancialPaymentMethod
import com.tarazara.app.documents.BusinessDocumentStatus
import com.tarazara.app.documents.BusinessDocumentType
import com.tarazara.app.documents.BusinessDocumentWithLines
import com.tarazara.app.finance.FinancialTransactionAllocationEntity
import com.tarazara.app.finance.FinancialTransactionRejectedException
import com.tarazara.app.finance.FinancialTransactionEntity
import com.tarazara.app.finance.FinancialTransactionSaveResult
import com.tarazara.app.finance.FinancialTransactionType
import com.tarazara.app.ui.components.TarazaraOutlinedCard
import com.tarazara.app.ui.components.TarazaraPrimaryButton
import com.tarazara.app.ui.components.TarazaraSecondaryButton
import com.tarazara.app.ui.components.TarazaraSectionHeader
import com.tarazara.app.ui.components.normalizeAmountInput
import com.tarazara.app.ui.components.parseWholeAmountOrNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.math.BigDecimal
import java.math.RoundingMode

@Composable
fun FinancialTransactionsScreen(onFormVisibilityChanged: (Boolean) -> Unit = {}, onOpenTreasury: () -> Unit = {}) {
    val context = LocalContext.current
    val database = remember(context) { TarazaraDatabase.getInstance(context) }
    val dao = remember(database) { database.financialTransactionDao() }
    val transactions by dao.observeRecentTransactions().collectAsState(initial = emptyList())
    val activeTreasuryAccounts by database.treasuryDao().observeActiveAccounts().collectAsState(initial = emptyList())
    val allocationBalances by dao.observeDocumentAllocationBalances().collectAsState(initial = emptyList())
    val allocationBalanceByDocumentId = remember(allocationBalances) { allocationBalances.associateBy { it.documentId } }
    val documents by database.businessDocumentDao().observeDocumentsWithLines()
        .collectAsState(initial = emptyList())
    val reversals by dao.observeReversals().collectAsState(initial = emptyList())
    val reversedIds = remember(reversals) { reversals.mapNotNull { it.reversalOfTransactionId }.toSet() }
    val customers by database.contactDao().observeContactsWithRole(ContactRole.CUSTOMER.name)
        .collectAsState(initial = emptyList())
    val suppliers by database.contactDao().observeContactsWithRole(ContactRole.SUPPLIER.name)
        .collectAsState(initial = emptyList())

    var showForm by rememberSaveable { mutableStateOf(false) }
    var typeName by rememberSaveable { mutableStateOf(FinancialTransactionType.CUSTOMER_RECEIPT.name) }
    var methodName by rememberSaveable { mutableStateOf(FinancialPaymentMethod.CASH.name) }
    var amountText by rememberSaveable { mutableStateOf("") }
    var currencyCode by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    val allocationAmounts = remember { mutableStateMapOf<Long, String>() }
    var selectedContactId by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedTreasuryAccountId by rememberSaveable { mutableStateOf<Long?>(null) }
    var typeMenuExpanded by rememberSaveable { mutableStateOf(false) }
    var methodMenuExpanded by rememberSaveable { mutableStateOf(false) }
    var contactMenuExpanded by rememberSaveable { mutableStateOf(false) }
    var treasuryAccountMenuExpanded by rememberSaveable { mutableStateOf(false) }
    var pendingReversal by remember { mutableStateOf<FinancialTransactionEntity?>(null) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val type = FinancialTransactionType.valueOf(typeName)
    val method = FinancialPaymentMethod.valueOf(methodName)
    val eligibleContacts = when (type) {
        FinancialTransactionType.CUSTOMER_RECEIPT -> customers
        FinancialTransactionType.SUPPLIER_PAYMENT -> suppliers
        else -> emptyList()
    }
    val selectedContact = eligibleContacts.firstOrNull { it.contact.id == selectedContactId }
    val eligibleTreasuryAccounts = activeTreasuryAccounts.filter { account ->
        account.currencyCode == currencyCode.trim().uppercase(Locale.ROOT) &&
            when (method) {
                FinancialPaymentMethod.CASH -> account.accountType == com.tarazara.app.finance.CashAccountType.CASH.name
                FinancialPaymentMethod.CARD, FinancialPaymentMethod.BANK_TRANSFER, FinancialPaymentMethod.CHEQUE ->
                    account.accountType == com.tarazara.app.finance.CashAccountType.BANK.name
                FinancialPaymentMethod.OTHER -> true
            }
    }
    val selectedTreasuryAccount = eligibleTreasuryAccounts.firstOrNull { it.id == selectedTreasuryAccountId }
    LaunchedEffect(showForm) { onFormVisibilityChanged(showForm) }
    LaunchedEffect(typeName, selectedContactId, currencyCode) { allocationAmounts.clear() }
    LaunchedEffect(currencyCode) { selectedTreasuryAccountId = null }
    val eligibleDocuments = documents.filter { row ->
        row.document.status == BusinessDocumentStatus.POSTED.name &&
            row.document.contactId == selectedContactId &&
            row.document.currencyCode == currencyCode.trim().uppercase(Locale.ROOT) &&
            when (type) {
                FinancialTransactionType.CUSTOMER_RECEIPT -> row.document.documentType == BusinessDocumentType.SALE.name
                FinancialTransactionType.SUPPLIER_PAYMENT -> row.document.documentType == BusinessDocumentType.PURCHASE.name
                else -> false
            }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        if (showForm) {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TarazaraSecondaryButton(onClick = { showForm = false }) {
                        Text(stringResource(R.string.common_back))
                    }
                    Text(
                        stringResource(R.string.finance_new_transaction),
                        modifier = Modifier.padding(start = 12.dp),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        TarazaraOutlinedCard {
                            TarazaraSectionHeader(
                                title = stringResource(R.string.finance_transaction_type),
                                subtitle = stringResource(R.string.finance_transaction_type_hint)
                            )
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                onClick = { typeMenuExpanded = true }
                            ) {
                                Column(Modifier.padding(14.dp)) {
                                    Text(financialTypeLabel(type), style = MaterialTheme.typography.titleMedium)
                                    Text(stringResource(R.string.finance_change_type), style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            DropdownMenu(expanded = typeMenuExpanded, onDismissRequest = { typeMenuExpanded = false }) {
                                FinancialTransactionType.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(financialTypeLabel(option)) },
                                        onClick = {
                                            typeName = option.name
                                            selectedContactId = null
                                            typeMenuExpanded = false
                                        }
                                    )
                                }
                            }
                            TarazaraSectionHeader(title = stringResource(R.string.finance_payment_method))
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                onClick = { methodMenuExpanded = true }
                            ) {
                                Column(Modifier.padding(14.dp)) {
                                    Text(financialMethodLabel(method), style = MaterialTheme.typography.titleMedium)
                                }
                            }
                            DropdownMenu(expanded = methodMenuExpanded, onDismissRequest = { methodMenuExpanded = false }) {
                                FinancialPaymentMethod.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(financialMethodLabel(option)) },
                                        onClick = { methodName = option.name; methodMenuExpanded = false }
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = amountText,
                                onValueChange = { amountText = normalizeAmountInput(it, maxDigits = 15) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                label = { Text(stringResource(R.string.finance_amount)) }
                            )
                            OutlinedTextField(
                                value = currencyCode,
                                onValueChange = { currencyCode = it.filter(Char::isLetter).take(3).uppercase(Locale.ROOT) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text(stringResource(R.string.finance_currency)) },
                                placeholder = { Text(stringResource(R.string.finance_currency_hint)) }
                            )
                            TarazaraSectionHeader(
                                title = stringResource(R.string.finance_select_treasury_account),
                                subtitle = stringResource(R.string.finance_treasury_account_required)
                            )
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                onClick = { treasuryAccountMenuExpanded = true }
                            ) {
                                Column(Modifier.padding(14.dp)) {
                                    Text(
                                        selectedTreasuryAccount?.let { "${it.name} · ${it.currencyCode}" }
                                            ?: stringResource(R.string.finance_select_treasury_account),
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = treasuryAccountMenuExpanded,
                                onDismissRequest = { treasuryAccountMenuExpanded = false }
                            ) {
                                eligibleTreasuryAccounts.forEach { account ->
                                    DropdownMenuItem(
                                        text = { Text("${account.name} · ${account.currencyCode}") },
                                        onClick = {
                                            selectedTreasuryAccountId = account.id
                                            treasuryAccountMenuExpanded = false
                                        }
                                    )
                                }
                            }
                            if (eligibleTreasuryAccounts.isEmpty()) {
                                TextButton(onClick = onOpenTreasury) {
                                    Text(stringResource(R.string.home_treasury_open))
                                }
                            }
                        }
                    }
                    if (type == FinancialTransactionType.CUSTOMER_RECEIPT ||
                        type == FinancialTransactionType.SUPPLIER_PAYMENT
                    ) {
                        item {
                            TarazaraOutlinedCard {
                                TarazaraSectionHeader(
                                    title = stringResource(R.string.finance_contact_required),
                                    subtitle = stringResource(R.string.finance_contact_hint)
                                )
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    onClick = { contactMenuExpanded = true }
                                ) {
                                    Column(Modifier.padding(14.dp)) {
                                        Text(
                                            selectedContact?.contact?.displayName
                                                ?: stringResource(R.string.finance_select_contact),
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                    }
                                }
                                DropdownMenu(
                                    expanded = contactMenuExpanded,
                                    onDismissRequest = { contactMenuExpanded = false }
                                ) {
                                    eligibleContacts.forEach { item ->
                                        DropdownMenuItem(
                                            text = { Text(item.contact.displayName) },
                                            onClick = {
                                                selectedContactId = item.contact.id
                                                contactMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                                if (eligibleContacts.isEmpty()) {
                                    Text(
                                        stringResource(R.string.finance_no_contacts),
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }

                    if ((type == FinancialTransactionType.CUSTOMER_RECEIPT ||
                            type == FinancialTransactionType.SUPPLIER_PAYMENT) &&
                        selectedContactId != null && currencyCode.matches(Regex("[A-Z]{3}"))
                    ) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                TarazaraSectionHeader(
                                    title = stringResource(R.string.finance_invoice_allocation_title),
                                    subtitle = stringResource(R.string.finance_invoice_allocation_hint)
                                )
                                if (eligibleDocuments.isEmpty()) {
                                    TarazaraOutlinedCard {
                                        Text(
                                            stringResource(R.string.finance_invoice_allocation_none),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                } else {
                                    eligibleDocuments.forEach { documentRow ->
                                        val invoiceTotal = documentTotalBaseUnits(documentRow)
                                        TarazaraOutlinedCard {
                                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Text(
                                                    documentRow.document.documentNumber,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                val allocatedAmount = allocationBalanceByDocumentId[documentRow.document.id]
                                                    ?.allocatedAmountBaseUnits ?: 0L
                                                val outstandingAmount = invoiceTotal?.let { total -> total - allocatedAmount }
                                                Text(
                                                    stringResource(
                                                        R.string.finance_invoice_total,
                                                        invoiceTotal?.let { NumberFormat.getIntegerInstance().format(it) } ?: "—"
                                                    ),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    stringResource(
                                                        R.string.finance_invoice_allocated,
                                                        NumberFormat.getIntegerInstance().format(allocatedAmount)
                                                    ),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    stringResource(
                                                        R.string.finance_invoice_outstanding,
                                                        outstandingAmount?.let { NumberFormat.getIntegerInstance().format(it) } ?: "—"
                                                    ),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (outstandingAmount != null && outstandingAmount < 0L)
                                                        MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                                )
                                                OutlinedTextField(
                                                    value = allocationAmounts[documentRow.document.id] ?: "",
                                                    onValueChange = {
                                                        allocationAmounts[documentRow.document.id] =
                                                            normalizeAmountInput(it, maxDigits = 15)
                                                    },
                                                    modifier = Modifier.fillMaxWidth(),
                                                    singleLine = true,
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                    label = { Text(stringResource(R.string.finance_allocation_amount)) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        TarazaraOutlinedCard {
                            OutlinedTextField(
                                value = note,
                                onValueChange = { note = it },
                                modifier = Modifier.fillMaxWidth(),
                                minLines = 2,
                                label = { Text(stringResource(R.string.finance_note)) }
                            )
                            TarazaraPrimaryButton(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    val amount = parseWholeAmountOrNull(amountText)
                                    if (amount == null || amount <= 0L || !currencyCode.matches(Regex("[A-Z]{3}"))) {
                                        scope.launch { snackbar.showSnackbar(context.getString(R.string.finance_invalid_amount_currency)) }
                                    } else if (selectedTreasuryAccount == null) {
                                        scope.launch { snackbar.showSnackbar(context.getString(R.string.finance_treasury_account_required)) }
                                    } else if (
                                        (type == FinancialTransactionType.CUSTOMER_RECEIPT ||
                                            type == FinancialTransactionType.SUPPLIER_PAYMENT) &&
                                        selectedContactId == null
                                    ) {
                                        scope.launch { snackbar.showSnackbar(context.getString(R.string.finance_contact_required_error)) }
                                    } else {
                                        scope.launch {
                                            val now = System.currentTimeMillis()
                                            val transactionId = (UUID.randomUUID().mostSignificantBits and Long.MAX_VALUE).coerceAtLeast(1L)
                                            val transaction = FinancialTransactionEntity(
                                                id = transactionId,
                                                transactionType = type.name,
                                                paymentMethod = method.name,
                                                amountBaseUnits = amount,
                                                currencyCode = currencyCode,
                                                occurredAtEpochMillis = now,
                                                createdAtEpochMillis = now,
                                                contactId = selectedContactId,
                                                cashAccountId = selectedTreasuryAccount.id,
                                                note = note.trim()
                                            )
                                            val invalidAllocationInput = allocationAmounts.values.any { value ->
                                                value.isNotBlank() && (parseWholeAmountOrNull(value)?.let { it <= 0L } != false)
                                            }
                                            val allocations = allocationAmounts.entries.mapNotNull { (documentId, value) ->
                                                val allocationAmount = parseWholeAmountOrNull(value)
                                                if (value.isBlank() || allocationAmount == null || allocationAmount <= 0L) null
                                                else FinancialTransactionAllocationEntity(
                                                    id = (UUID.randomUUID().mostSignificantBits and Long.MAX_VALUE).coerceAtLeast(1L),
                                                    transactionId = transactionId,
                                                    documentId = documentId,
                                                    amountBaseUnits = allocationAmount,
                                                    currencyCode = currencyCode,
                                                    createdAtEpochMillis = now
                                                )
                                            }
                                            if (invalidAllocationInput) {
                                                snackbar.showSnackbar(context.getString(R.string.finance_allocation_invalid))
                                                return@launch
                                            }
                                            val operation = runCatching {
                                                dao.recordTransactionWithAllocations(transaction, allocations)
                                            }
                                            val result = operation.getOrNull()
                                            val rejected = operation.exceptionOrNull() as? FinancialTransactionRejectedException
                                            if (result == FinancialTransactionSaveResult.SAVED) {
                                                amountText = ""
                                                note = ""
                                                selectedContactId = null
                                                selectedTreasuryAccountId = null
                                                allocationAmounts.clear()
                                                showForm = false
                                                snackbar.showSnackbar(context.getString(R.string.finance_saved))
                                            } else {
                                                val message = when (rejected?.result ?: result) {
                                                    FinancialTransactionSaveResult.CONTACT_INACTIVE -> R.string.finance_contact_inactive
                                                    FinancialTransactionSaveResult.CONTACT_ROLE_MISMATCH -> R.string.finance_contact_role_mismatch
                                                    FinancialTransactionSaveResult.ALLOCATION_EXCEEDS_TRANSACTION -> R.string.finance_allocation_exceeds_transaction
                                                    FinancialTransactionSaveResult.DOCUMENT_ALREADY_FULLY_ALLOCATED -> R.string.finance_allocation_invoice_full
                                                    FinancialTransactionSaveResult.DOCUMENT_AMOUNT_NOT_WHOLE_UNIT -> R.string.finance_allocation_fractional_total
                                                    FinancialTransactionSaveResult.TREASURY_INSUFFICIENT_FUNDS -> R.string.finance_treasury_insufficient_funds
                                                    FinancialTransactionSaveResult.TREASURY_ACCOUNT_NOT_FOUND,
                                                    FinancialTransactionSaveResult.TREASURY_ACCOUNT_INACTIVE,
                                                    FinancialTransactionSaveResult.TREASURY_CURRENCY_MISMATCH,
                                                    FinancialTransactionSaveResult.TREASURY_ACCOUNT_TYPE_MISMATCH -> R.string.finance_treasury_account_invalid
                                                    else -> if (allocations.isNotEmpty()) R.string.finance_allocation_failed else R.string.finance_save_failed
                                                }
                                                snackbar.showSnackbar(context.getString(message))
                                            }
                                        }
                                    }
                                }
                            ) { Text(stringResource(R.string.finance_save_transaction)) }
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(stringResource(R.string.finance_eyebrow), style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.finance_title), style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.finance_subtitle), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TarazaraPrimaryButton(
                    onClick = { showForm = true },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.finance_new_transaction)) }
                TarazaraSecondaryButton(
                    onClick = onOpenTreasury,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.home_treasury_open)) }
                TarazaraSectionHeader(
                    title = stringResource(R.string.finance_recent_transactions),
                    subtitle = stringResource(R.string.finance_recent_count, transactions.size)
                )
                if (transactions.isEmpty()) {
                    TarazaraOutlinedCard {
                        Text(stringResource(R.string.finance_empty_title), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.finance_empty_hint), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(transactions, key = { it.id }) { row ->
                            TarazaraOutlinedCard {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(financialTypeLabel(FinancialTransactionType.valueOf(row.transactionType)),
                                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                        row.contactDisplayNameSnapshot?.let {
                                            Text(it, style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        row.cashAccountNameSnapshot?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                        row.documentNumberSnapshot?.let {
                                            Text(it, style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Text(
                                            financialMethodLabel(FinancialPaymentMethod.valueOf(row.paymentMethod)) +
                                                " · " + DateFormatShort(row.occurredAtEpochMillis),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            NumberFormat.getIntegerInstance().format(row.amountBaseUnits),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(row.currencyCode, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                if (row.reversalOfTransactionId != null) {
                                    Text(stringResource(R.string.finance_reversal_entry),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error)
                                } else if (row.id !in reversedIds) {
                                    TextButton(onClick = { pendingReversal = row }) {
                                        Text(stringResource(R.string.finance_reverse_action))
                                    }
                                } else {
                                    Text(stringResource(R.string.finance_already_reversed),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingReversal?.let { original ->
        AlertDialog(
            onDismissRequest = { pendingReversal = null },
            title = { Text(stringResource(R.string.finance_reverse_title)) },
            text = { Text(stringResource(R.string.finance_reverse_confirmation)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingReversal = null
                    scope.launch {
                        val now = System.currentTimeMillis()
                        val result = runCatching {
                            dao.reverseTransaction(
                                originalId = original.id,
                                reversalId = (UUID.randomUUID().mostSignificantBits and Long.MAX_VALUE).coerceAtLeast(1L),
                                occurredAtEpochMillis = now,
                                createdAtEpochMillis = now,
                                note = context.getString(R.string.finance_reversal_note)
                            )
                        }.getOrNull()
                        snackbar.showSnackbar(
                            context.getString(
                                if (result == FinancialTransactionSaveResult.SAVED) R.string.finance_reversal_saved
                                else R.string.finance_reversal_failed
                            )
                        )
                    }
                }) { Text(stringResource(R.string.finance_reverse_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingReversal = null }) {
                    Text(stringResource(R.string.common_back))
                }
            }
        )
    }
}

private fun documentTotalBaseUnits(document: BusinessDocumentWithLines): Long? = try {
    document.lines.fold(BigDecimal.ZERO) { total, line ->
        total.add(
            BigDecimal.valueOf(line.quantityMicros)
                .multiply(BigDecimal.valueOf(line.unitPriceBaseUnits))
                .divide(BigDecimal.valueOf(1_000_000L), 12, RoundingMode.UNNECESSARY)
        )
    }.longValueExact()
} catch (_: ArithmeticException) {
    null
}

@Composable
private fun financialTypeLabel(type: FinancialTransactionType): String = when (type) {
    FinancialTransactionType.CUSTOMER_RECEIPT -> stringResource(R.string.finance_type_customer_receipt)
    FinancialTransactionType.SUPPLIER_PAYMENT -> stringResource(R.string.finance_type_supplier_payment)
    FinancialTransactionType.OTHER_INCOME -> stringResource(R.string.finance_type_other_income)
    FinancialTransactionType.EXPENSE -> stringResource(R.string.finance_type_expense)
}

@Composable
private fun financialMethodLabel(method: FinancialPaymentMethod): String = when (method) {
    FinancialPaymentMethod.CASH -> stringResource(R.string.finance_method_cash)
    FinancialPaymentMethod.CARD -> stringResource(R.string.finance_method_card)
    FinancialPaymentMethod.BANK_TRANSFER -> stringResource(R.string.finance_method_bank_transfer)
    FinancialPaymentMethod.CHEQUE -> stringResource(R.string.finance_method_cheque)
    FinancialPaymentMethod.OTHER -> stringResource(R.string.finance_method_other)
}

@Composable
private fun DateFormatShort(epochMillis: Long): String =
    java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT)
        .format(Date(epochMillis))
