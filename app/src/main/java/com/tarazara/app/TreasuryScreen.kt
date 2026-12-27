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
import androidx.compose.material3.Checkbox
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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import com.tarazara.app.data.TarazaraDatabase
import com.tarazara.app.finance.CashAccountEntity
import com.tarazara.app.finance.CashAccountType
import com.tarazara.app.finance.TreasuryAccountBalance
import com.tarazara.app.finance.TreasurySaveResult
import com.tarazara.app.finance.parseTreasuryStatementDateStartMillis
import com.tarazara.app.finance.nextTreasuryStatementDayStartMillis
import com.tarazara.app.finance.TreasuryTransferEntity
import com.tarazara.app.finance.TreasuryStatementEntry
import com.tarazara.app.finance.TreasuryStatementExportData
import com.tarazara.app.finance.TreasuryStatementExportRow
import com.tarazara.app.finance.buildTreasuryStatementCsv
import com.tarazara.app.finance.buildTreasuryStatementPdf
import com.tarazara.app.ui.components.TarazaraOutlinedCard
import com.tarazara.app.ui.components.TarazaraPrimaryButton
import com.tarazara.app.ui.components.TarazaraSecondaryButton
import com.tarazara.app.ui.components.TarazaraSectionHeader
import com.tarazara.app.ui.components.normalizeAmountInput
import com.tarazara.app.ui.components.parseWholeAmountOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@Composable
fun TreasuryScreen(
    onBack: () -> Unit,
    onFormVisibilityChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val database = remember(context) { TarazaraDatabase.getInstance(context) }
    val dao = remember(database) { database.treasuryDao() }
    val accounts by dao.observeAccountsWithBalances().collectAsState(initial = emptyList())
    val transfers by dao.observeRecentTransfers().collectAsState(initial = emptyList())
    val reversals by dao.observeTransferReversals().collectAsState(initial = emptyList())
    val reversedTransferIds = remember(reversals) { reversals.mapNotNull { it.reversalOfTransferId }.toSet() }
    var selectedStatementAccountId by rememberSaveable { mutableStateOf<Long?>(null) }
    var statementStartDate by rememberSaveable { mutableStateOf("") }
    var statementEndDate by rememberSaveable { mutableStateOf("") }
    var statementType by rememberSaveable { mutableStateOf("ALL") }
    var statementTypeMenu by rememberSaveable { mutableStateOf(false) }
    val statementFlow = remember(dao, selectedStatementAccountId) {
        selectedStatementAccountId?.let { dao.observeAccountStatement(it) } ?: flowOf(emptyList())
    }
    val statement by statementFlow.collectAsState(initial = emptyList())

    var showAccountForm by rememberSaveable { mutableStateOf(false) }
    var showTransferForm by rememberSaveable { mutableStateOf(false) }
    var accountName by rememberSaveable { mutableStateOf("") }
    var accountTypeName by rememberSaveable { mutableStateOf(CashAccountType.CASH.name) }
    var accountCurrency by rememberSaveable { mutableStateOf("") }
    var openingBalanceText by rememberSaveable { mutableStateOf("") }
    var allowNegativeBalance by rememberSaveable { mutableStateOf(false) }
    var accountTypeMenu by rememberSaveable { mutableStateOf(false) }
    var fromAccountId by rememberSaveable { mutableStateOf<Long?>(null) }
    var toAccountId by rememberSaveable { mutableStateOf<Long?>(null) }
    var transferAmountText by rememberSaveable { mutableStateOf("") }
    var transferNote by rememberSaveable { mutableStateOf("") }
    var fromMenu by rememberSaveable { mutableStateOf(false) }
    var toMenu by rememberSaveable { mutableStateOf(false) }
    var pendingTransferReversal by remember { mutableStateOf<TreasuryTransferEntity?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var pendingStatementExport by remember { mutableStateOf<TreasuryStatementExportData?>(null) }
    val csvExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val exportData = pendingStatementExport
        pendingStatementExport = null
        if (uri != null && exportData != null) {
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(buildTreasuryStatementCsv(exportData)) }
                            ?: error("Unable to open CSV destination")
                    }
                    snackbar.showSnackbar(context.getString(R.string.treasury_export_saved))
                } catch (_: Exception) {
                    snackbar.showSnackbar(context.getString(R.string.treasury_export_failed))
                }
            }
        }
    }
    val pdfExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val exportData = pendingStatementExport
        pendingStatementExport = null
        if (uri != null && exportData != null) {
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(buildTreasuryStatementPdf(exportData)) }
                            ?: error("Unable to open PDF destination")
                    }
                    snackbar.showSnackbar(context.getString(R.string.treasury_export_saved))
                } catch (_: Exception) {
                    snackbar.showSnackbar(context.getString(R.string.treasury_export_failed))
                }
            }
        }
    }
    val activeAccounts = accounts.filter { it.isActive }
    val selectedFrom = activeAccounts.firstOrNull { it.accountId == fromAccountId }
    val eligibleDestinations = activeAccounts.filter {
        it.accountId != fromAccountId && it.currencyCode == selectedFrom?.currencyCode
    }
    val selectedTo = eligibleDestinations.firstOrNull { it.accountId == toAccountId }

    LaunchedEffect(showAccountForm, showTransferForm) {
        onFormVisibilityChanged(showAccountForm || showTransferForm)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        when {
            showAccountForm -> Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TarazaraSecondaryButton(onClick = { showAccountForm = false }) {
                        Text(stringResource(R.string.common_back))
                    }
                    Text(stringResource(R.string.treasury_new_account), modifier = Modifier.padding(start = 12.dp),
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item {
                        TarazaraOutlinedCard {
                            OutlinedTextField(
                                value = accountName, onValueChange = { accountName = it },
                                modifier = Modifier.fillMaxWidth(), singleLine = true,
                                label = { Text(stringResource(R.string.treasury_account_name)) }
                            )
                            TarazaraSectionHeader(title = stringResource(R.string.treasury_account_type))
                            Surface(
                                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                onClick = { accountTypeMenu = true }
                            ) {
                                Text(
                                    stringResource(if (accountTypeName == CashAccountType.CASH.name) R.string.treasury_type_cash else R.string.treasury_type_bank),
                                    modifier = Modifier.padding(14.dp), style = MaterialTheme.typography.titleMedium
                                )
                            }
                            DropdownMenu(expanded = accountTypeMenu, onDismissRequest = { accountTypeMenu = false }) {
                                CashAccountType.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(stringResource(if (option == CashAccountType.CASH) R.string.treasury_type_cash else R.string.treasury_type_bank)) },
                                        onClick = { accountTypeName = option.name; accountTypeMenu = false }
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = accountCurrency,
                                onValueChange = { accountCurrency = it.filter(Char::isLetter).take(3).uppercase(Locale.ROOT) },
                                modifier = Modifier.fillMaxWidth(), singleLine = true,
                                label = { Text(stringResource(R.string.finance_currency)) },
                                placeholder = { Text(stringResource(R.string.finance_currency_hint)) }
                            )
                            OutlinedTextField(
                                value = openingBalanceText,
                                onValueChange = { openingBalanceText = normalizeAmountInput(it, maxDigits = 15) },
                                modifier = Modifier.fillMaxWidth(), singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                label = { Text(stringResource(R.string.treasury_opening_balance)) }
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = allowNegativeBalance, onCheckedChange = { allowNegativeBalance = it })
                                Text(stringResource(R.string.treasury_allow_negative))
                            }
                            TarazaraPrimaryButton(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    val opening = if (openingBalanceText.isBlank()) 0L else parseWholeAmountOrNull(openingBalanceText)
                                    if (accountName.isBlank() || !accountCurrency.matches(Regex("[A-Z]{3}")) || opening == null || opening < 0L) {
                                        scope.launch { snackbar.showSnackbar(context.getString(R.string.treasury_invalid_account)) }
                                    } else {
                                        scope.launch {
                                            val now = System.currentTimeMillis()
                                            val id = (UUID.randomUUID().mostSignificantBits and Long.MAX_VALUE).coerceAtLeast(1L)
                                            val result = dao.createAccount(CashAccountEntity(
                                                id = id, name = accountName.trim(), accountType = accountTypeName,
                                                currencyCode = accountCurrency, openingBalanceBaseUnits = opening,
                                                allowNegativeBalance = allowNegativeBalance, isActive = true,
                                                createdAtEpochMillis = now
                                            ))
                                            if (result == TreasurySaveResult.SAVED) {
                                                accountName = ""; accountCurrency = ""; openingBalanceText = ""
                                                allowNegativeBalance = false; showAccountForm = false
                                                snackbar.showSnackbar(context.getString(R.string.treasury_account_saved))
                                            } else snackbar.showSnackbar(context.getString(R.string.treasury_invalid_account))
                                        }
                                    }
                                }
                            ) { Text(stringResource(R.string.treasury_save_account)) }
                        }
                    }
                }
            }

            showTransferForm -> Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TarazaraSecondaryButton(onClick = { showTransferForm = false }) { Text(stringResource(R.string.common_back)) }
                    Text(stringResource(R.string.treasury_new_transfer), modifier = Modifier.padding(start = 12.dp),
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                TarazaraOutlinedCard {
                    TarazaraSectionHeader(title = stringResource(R.string.treasury_from_account))
                    Surface(
                        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant, onClick = { fromMenu = true }
                    ) {
                        Text(selectedFrom?.let { "${it.name} · ${it.currencyCode}" } ?: stringResource(R.string.treasury_select_account),
                            modifier = Modifier.padding(14.dp))
                    }
                    DropdownMenu(expanded = fromMenu, onDismissRequest = { fromMenu = false }) {
                        activeAccounts.forEach { account ->
                            DropdownMenuItem(text = { Text("${account.name} · ${account.currencyCode}") }, onClick = {
                                fromAccountId = account.accountId
                                toAccountId = null
                                fromMenu = false
                            })
                        }
                    }
                    TarazaraSectionHeader(title = stringResource(R.string.treasury_to_account))
                    Surface(
                        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant, onClick = { toMenu = true }
                    ) {
                        Text(selectedTo?.let { "${it.name} · ${it.currencyCode}" } ?: stringResource(R.string.treasury_select_account),
                            modifier = Modifier.padding(14.dp))
                    }
                    DropdownMenu(expanded = toMenu, onDismissRequest = { toMenu = false }) {
                        eligibleDestinations.forEach { account ->
                            DropdownMenuItem(text = { Text("${account.name} · ${account.currencyCode}") }, onClick = {
                                toAccountId = account.accountId
                                toMenu = false
                            })
                        }
                    }
                    OutlinedTextField(
                        value = transferAmountText,
                        onValueChange = { transferAmountText = normalizeAmountInput(it, maxDigits = 15) },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        label = { Text(stringResource(R.string.finance_amount)) }
                    )
                    OutlinedTextField(
                        value = transferNote, onValueChange = { transferNote = it },
                        modifier = Modifier.fillMaxWidth(), minLines = 2,
                        label = { Text(stringResource(R.string.finance_note)) }
                    )
                    TarazaraPrimaryButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val amount = parseWholeAmountOrNull(transferAmountText)
                            if (selectedFrom == null || selectedTo == null || amount == null || amount <= 0L) {
                                scope.launch { snackbar.showSnackbar(context.getString(R.string.treasury_invalid_transfer)) }
                            } else {
                                scope.launch {
                                    val now = System.currentTimeMillis()
                                    val id = (UUID.randomUUID().mostSignificantBits and Long.MAX_VALUE).coerceAtLeast(1L)
                                    val result = dao.recordTransfer(TreasuryTransferEntity(
                                        id = id, fromAccountId = selectedFrom.accountId, toAccountId = selectedTo.accountId,
                                        amountBaseUnits = amount, currencyCode = selectedFrom.currencyCode,
                                        occurredAtEpochMillis = now, createdAtEpochMillis = now, note = transferNote.trim()
                                    ))
                                    when (result) {
                                        TreasurySaveResult.SAVED -> {
                                            transferAmountText = ""; transferNote = ""; showTransferForm = false
                                            snackbar.showSnackbar(context.getString(R.string.treasury_transfer_saved))
                                        }
                                        TreasurySaveResult.INSUFFICIENT_FUNDS ->
                                            snackbar.showSnackbar(context.getString(R.string.treasury_insufficient_funds))
                                        else -> snackbar.showSnackbar(context.getString(R.string.treasury_invalid_transfer))
                                    }
                                }
                            }
                        }
                    ) { Text(stringResource(R.string.treasury_save_transfer)) }
                }
            }

            else -> Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TarazaraSecondaryButton(onClick = onBack) { Text(stringResource(R.string.common_back)) }
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(stringResource(R.string.treasury_eyebrow), style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary)
                        Text(stringResource(R.string.treasury_title), style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TarazaraPrimaryButton(modifier = Modifier.weight(1f), onClick = { showAccountForm = true }) {
                        Text(stringResource(R.string.treasury_new_account))
                    }
                    TarazaraSecondaryButton(modifier = Modifier.weight(1f), onClick = { showTransferForm = true }) {
                        Text(stringResource(R.string.treasury_new_transfer))
                    }
                }
                TarazaraSectionHeader(title = stringResource(R.string.treasury_accounts), subtitle = stringResource(R.string.treasury_accounts_hint))
                if (accounts.isEmpty()) {
                    TarazaraOutlinedCard {
                        Text(stringResource(R.string.treasury_empty_title), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.treasury_empty_hint), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(accounts, key = { it.accountId }) { account ->
                        TarazaraOutlinedCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(account.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        stringResource(if (account.accountType == CashAccountType.CASH.name) R.string.treasury_type_cash else R.string.treasury_type_bank) +
                                            " · " + account.currencyCode,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        stringResource(R.string.treasury_opening_balance_value, NumberFormat.getIntegerInstance().format(account.openingBalanceBaseUnits)),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(NumberFormat.getIntegerInstance().format(account.balanceBaseUnits),
                                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                                        color = if (account.balanceBaseUnits < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                                    Text(account.currencyCode, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            TextButton(onClick = {
                                selectedStatementAccountId = if (selectedStatementAccountId == account.accountId) null else account.accountId
                            }) {
                                Text(stringResource(
                                    if (selectedStatementAccountId == account.accountId) R.string.treasury_hide_statement
                                    else R.string.treasury_view_statement
                                ))
                            }
                            if (selectedStatementAccountId == account.accountId) {
                                val startMillis = if (statementStartDate.isBlank()) null else parseTreasuryStatementDateStartMillis(statementStartDate)
                                val endDayStartMillis = if (statementEndDate.isBlank()) null else parseTreasuryStatementDateStartMillis(statementEndDate)
                                val endExclusiveMillis = endDayStartMillis?.let { nextTreasuryStatementDayStartMillis(it) }
                                val invalidDate = (statementStartDate.isNotBlank() && startMillis == null) ||
                                    (statementEndDate.isNotBlank() && endDayStartMillis == null) ||
                                    (startMillis != null && endDayStartMillis != null && startMillis > endDayStartMillis)
                                val periodEntries = if (invalidDate) emptyList() else statement.filter { entry ->
                                    (startMillis == null || entry.occurredAtEpochMillis >= startMillis) &&
                                        (endExclusiveMillis == null || entry.occurredAtEpochMillis < endExclusiveMillis)
                                }
                                val visibleEntries = periodEntries.filter { statementType == "ALL" || it.entryType == statementType }
                                val allNet = statement.fold(BigDecimal.ZERO) { total, entry ->
                                    total.add(BigDecimal.valueOf(entry.signedAmountBaseUnits))
                                }
                                val historicalOpening = BigDecimal.valueOf(account.balanceBaseUnits).subtract(allNet)
                                val beforePeriodNet = if (startMillis == null) BigDecimal.ZERO else statement
                                    .filter { it.occurredAtEpochMillis < startMillis }
                                    .fold(BigDecimal.ZERO) { total, entry -> total.add(BigDecimal.valueOf(entry.signedAmountBaseUnits)) }
                                val periodOpening = historicalOpening.add(beforePeriodNet)
                                val periodNet = periodEntries.fold(BigDecimal.ZERO) { total, entry ->
                                    total.add(BigDecimal.valueOf(entry.signedAmountBaseUnits))
                                }
                                val periodClosing = periodOpening.add(periodNet)
                                val inflows = visibleEntries.filter { it.signedAmountBaseUnits > 0L }
                                    .fold(BigDecimal.ZERO) { total, entry -> total.add(BigDecimal.valueOf(entry.signedAmountBaseUnits)) }
                                val outflows = visibleEntries.filter { it.signedAmountBaseUnits < 0L }
                                    .fold(BigDecimal.ZERO) { total, entry -> total.add(BigDecimal.valueOf(entry.signedAmountBaseUnits).abs()) }
                                TarazaraSectionHeader(title = stringResource(R.string.treasury_statement_title))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = statementStartDate, onValueChange = { statementStartDate = it.take(10) },
                                        modifier = Modifier.weight(1f), singleLine = true,
                                        label = { Text(stringResource(R.string.treasury_statement_start_date)) },
                                        placeholder = { Text(stringResource(R.string.treasury_statement_date_hint)) }
                                    )
                                    OutlinedTextField(
                                        value = statementEndDate, onValueChange = { statementEndDate = it.take(10) },
                                        modifier = Modifier.weight(1f), singleLine = true,
                                        label = { Text(stringResource(R.string.treasury_statement_end_date)) },
                                        placeholder = { Text(stringResource(R.string.treasury_statement_date_hint)) }
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        onClick = { statementTypeMenu = true }
                                    ) {
                                        Text(stringResource(statementTypeLabel(statementType)), modifier = Modifier.padding(14.dp),
                                            style = MaterialTheme.typography.bodyMedium)
                                    }
                                    DropdownMenu(expanded = statementTypeMenu, onDismissRequest = { statementTypeMenu = false }) {
                                        listOf("ALL", "CUSTOMER_RECEIPT", "SUPPLIER_PAYMENT", "OTHER_INCOME", "EXPENSE", "TRANSFER_IN", "TRANSFER_OUT").forEach { type ->
                                            DropdownMenuItem(
                                                text = { Text(stringResource(statementTypeLabel(type))) },
                                                onClick = { statementType = type; statementTypeMenu = false }
                                            )
                                        }
                                    }
                                    TextButton(onClick = {
                                        statementStartDate = ""
                                        statementEndDate = ""
                                        statementType = "ALL"
                                    }) { Text(stringResource(R.string.treasury_statement_clear_filters)) }
                                }
                                if (!invalidDate) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(onClick = {
                                            pendingStatementExport = buildTreasuryExportData(
                                                context, account.name, account.currencyCode, statementStartDate, statementEndDate,
                                                context.getString(statementTypeLabel(statementType)), periodOpening, inflows, outflows,
                                                periodClosing, visibleEntries
                                            )
                                            csvExportLauncher.launch("tarazara_${safeExportFileName(account.name)}_statement.csv")
                                        }) { Text(stringResource(R.string.treasury_export_csv)) }
                                        TextButton(onClick = {
                                            pendingStatementExport = buildTreasuryExportData(
                                                context, account.name, account.currencyCode, statementStartDate, statementEndDate,
                                                context.getString(statementTypeLabel(statementType)), periodOpening, inflows, outflows,
                                                periodClosing, visibleEntries
                                            )
                                            pdfExportLauncher.launch("tarazara_${safeExportFileName(account.name)}_statement.pdf")
                                        }) { Text(stringResource(R.string.treasury_export_pdf)) }
                                    }
                                }
                                if (invalidDate) {
                                    Text(stringResource(R.string.treasury_statement_invalid_date), color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodySmall)
                                } else {
                                    Text(stringResource(R.string.treasury_statement_period_opening, NumberFormat.getIntegerInstance().format(periodOpening)),
                                        style = MaterialTheme.typography.bodySmall)
                                    Text(stringResource(R.string.treasury_statement_inflows, NumberFormat.getIntegerInstance().format(inflows)),
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                    Text(stringResource(R.string.treasury_statement_outflows, NumberFormat.getIntegerInstance().format(outflows)),
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                    Text(stringResource(R.string.treasury_statement_period_closing, NumberFormat.getIntegerInstance().format(periodClosing)),
                                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    if (visibleEntries.isEmpty()) {
                                        Text(stringResource(R.string.treasury_statement_no_filtered_rows), style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    } else {
                                        visibleEntries.forEach { entry ->
                                            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text(stringResource(statementEntryLabel(entry.entryType)), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                                    entry.counterpartySnapshot?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                                                    entry.referenceSnapshot?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
                                                    if (entry.note.isNotBlank()) Text(entry.note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    Text(java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(Date(entry.occurredAtEpochMillis)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                                Column(horizontalAlignment = Alignment.End) {
                                                    Text(NumberFormat.getIntegerInstance().format(kotlin.math.abs(entry.signedAmountBaseUnits)),
                                                        color = if (entry.signedAmountBaseUnits >= 0L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                                        fontWeight = FontWeight.SemiBold)
                                                    if (entry.isReversal) Text(stringResource(R.string.treasury_statement_reversal),
                                                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    stringResource(if (account.isActive) R.string.treasury_account_active else R.string.treasury_account_inactive),
                                    modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall,
                                    color = if (account.isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                )
                                TextButton(onClick = {
                                    scope.launch {
                                        dao.updateAccountProfile(account.accountId, account.name, !account.isActive)
                                    }
                                }) { Text(stringResource(if (account.isActive) R.string.treasury_deactivate else R.string.treasury_activate)) }
                            }
                        }
                    }
                    item {
                        TarazaraSectionHeader(title = stringResource(R.string.treasury_recent_transfers))
                    }
                    items(transfers, key = { it.id }) { transfer ->
                        TarazaraOutlinedCard {
                            Text(
                                "${transfer.fromAccountNameSnapshot ?: transfer.fromAccountId} → ${transfer.toAccountNameSnapshot ?: transfer.toAccountId}",
                                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${NumberFormat.getIntegerInstance().format(transfer.amountBaseUnits)} ${transfer.currencyCode}",
                                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                                    Text(
                                        java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT)
                                            .format(Date(transfer.occurredAtEpochMillis)),
                                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (transfer.reversalOfTransferId != null) {
                                    Text(stringResource(R.string.treasury_transfer_reversal), color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.labelSmall)
                                } else if (transfer.id !in reversedTransferIds) {
                                    TextButton(onClick = { pendingTransferReversal = transfer }) {
                                        Text(stringResource(R.string.treasury_reverse_transfer))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingTransferReversal?.let { transfer ->
        AlertDialog(
            onDismissRequest = { pendingTransferReversal = null },
            title = { Text(stringResource(R.string.treasury_reverse_title)) },
            text = { Text(stringResource(R.string.treasury_reverse_confirmation)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingTransferReversal = null
                    scope.launch {
                        val now = System.currentTimeMillis()
                        val id = (UUID.randomUUID().mostSignificantBits and Long.MAX_VALUE).coerceAtLeast(1L)
                        val result = dao.reverseTransfer(transfer.id, id, now, now, context.getString(R.string.treasury_reverse_note))
                        snackbar.showSnackbar(context.getString(
                            if (result == TreasurySaveResult.SAVED) R.string.treasury_transfer_reversed
                            else if (result == TreasurySaveResult.INSUFFICIENT_FUNDS) R.string.treasury_reverse_insufficient
                            else R.string.treasury_reverse_failed
                        ))
                    }
                }) { Text(stringResource(R.string.finance_reverse_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingTransferReversal = null }) { Text(stringResource(R.string.common_back)) }
            }
        )
    }
}


private fun statementEntryLabel(type: String): Int = when (type) {
    "CUSTOMER_RECEIPT" -> R.string.finance_type_customer_receipt
    "SUPPLIER_PAYMENT" -> R.string.finance_type_supplier_payment
    "OTHER_INCOME" -> R.string.finance_type_other_income
    "EXPENSE" -> R.string.finance_type_expense
    "TRANSFER_IN" -> R.string.treasury_statement_transfer_in
    "TRANSFER_OUT" -> R.string.treasury_statement_transfer_out
    else -> R.string.treasury_statement_title
}


private fun statementTypeLabel(type: String): Int = when (type) {
    "CUSTOMER_RECEIPT" -> R.string.finance_type_customer_receipt
    "SUPPLIER_PAYMENT" -> R.string.finance_type_supplier_payment
    "OTHER_INCOME" -> R.string.finance_type_other_income
    "EXPENSE" -> R.string.finance_type_expense
    "TRANSFER_IN" -> R.string.treasury_statement_transfer_in
    "TRANSFER_OUT" -> R.string.treasury_statement_transfer_out
    else -> R.string.treasury_statement_filter_all
}

private fun safeExportFileName(value: String): String =
    value.replace(Regex("[^\\p{L}\\p{N}-]+"), "_").trim('_').ifBlank { "account" }

private fun buildTreasuryExportData(
    context: android.content.Context,
    accountName: String,
    currencyCode: String,
    startDate: String,
    endDate: String,
    typeLabel: String,
    opening: BigDecimal,
    inflows: BigDecimal,
    outflows: BigDecimal,
    closing: BigDecimal,
    entries: List<TreasuryStatementEntry>
): TreasuryStatementExportData {
    val numberFormat = NumberFormat.getIntegerInstance()
    val dateFormat = java.text.DateFormat.getDateTimeInstance(
        java.text.DateFormat.SHORT, java.text.DateFormat.SHORT, Locale.getDefault()
    )
    val period = if (startDate.isBlank() && endDate.isBlank()) {
        context.getString(R.string.treasury_export_all_period)
    } else {
        context.getString(R.string.treasury_export_period, startDate.ifBlank { "—" }, endDate.ifBlank { "—" })
    }
    return TreasuryStatementExportData(
        title = context.getString(R.string.treasury_statement_title),
        isRtl = context.resources.configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL,
        accountLabel = context.getString(R.string.treasury_export_account),
        accountName = accountName,
        currencyCode = currencyCode,
        periodLabel = "$period · ${context.getString(R.string.treasury_export_type)}: $typeLabel",
        openingLabel = context.getString(R.string.treasury_export_opening),
        openingBalance = numberFormat.format(opening),
        inflowsLabel = context.getString(R.string.treasury_export_inflows),
        inflows = numberFormat.format(inflows),
        outflowsLabel = context.getString(R.string.treasury_export_outflows),
        outflows = numberFormat.format(outflows),
        closingLabel = context.getString(R.string.treasury_export_closing),
        closingBalance = numberFormat.format(closing),
        dateHeader = context.getString(R.string.treasury_export_date),
        typeHeader = context.getString(R.string.treasury_export_movement_type),
        counterpartyHeader = context.getString(R.string.treasury_export_counterparty),
        referenceHeader = context.getString(R.string.treasury_export_reference),
        noteHeader = context.getString(R.string.treasury_export_note),
        amountHeader = context.getString(R.string.treasury_export_amount),
        reversalLabel = context.getString(R.string.treasury_statement_reversal),
        entries = entries.map { entry ->
            val sign = if (entry.signedAmountBaseUnits >= 0L) "+" else "−"
            TreasuryStatementExportRow(
                date = dateFormat.format(Date(entry.occurredAtEpochMillis)),
                type = context.getString(statementEntryLabel(entry.entryType)),
                counterparty = entry.counterpartySnapshot.orEmpty(),
                reference = entry.referenceSnapshot.orEmpty(),
                note = entry.note,
                amount = sign + numberFormat.format(kotlin.math.abs(entry.signedAmountBaseUnits)) + " " + currencyCode,
                reversalLabel = if (entry.isReversal) context.getString(R.string.treasury_statement_reversal) else ""
            )
        }
    )
}
