package com.tarazara.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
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
import com.tarazara.app.catalog.CatalogItem
import com.tarazara.app.catalog.CatalogRepository
import com.tarazara.app.contacts.ContactRole
import com.tarazara.app.contacts.ContactWithRoles
import com.tarazara.app.data.TarazaraDatabase
import com.tarazara.app.documents.BusinessDocumentCreateResult
import com.tarazara.app.documents.BusinessDocumentEntity
import com.tarazara.app.documents.BusinessDocumentLineEntity
import com.tarazara.app.documents.BusinessDocumentPostResult
import com.tarazara.app.documents.BusinessDocumentStatus
import com.tarazara.app.documents.BusinessDocumentType
import com.tarazara.app.documents.BusinessDocumentWithLines
import com.tarazara.app.documents.calculateDocumentLineAmountExact
import com.tarazara.app.documents.calculateDocumentTotalExact
import com.tarazara.app.ui.components.TarazaraAmountField
import com.tarazara.app.ui.components.TarazaraOutlinedCard
import com.tarazara.app.ui.components.TarazaraPrimaryButton
import com.tarazara.app.ui.components.TarazaraSecondaryButton
import com.tarazara.app.ui.components.TarazaraSectionHeader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import java.util.UUID

@Composable
fun BusinessDocumentsScreen(onFormVisibilityChanged: (Boolean) -> Unit = {}) {
    val context = LocalContext.current
    val database = remember(context) { TarazaraDatabase.getInstance(context) }
    val catalogRepository = remember(context) {
        CatalogRepository(database.catalogItemDao(), database.catalogOptionDao())
    }
    val catalogItems by catalogRepository.observeItems().collectAsState(initial = emptyList())
    val documents by database.businessDocumentDao().observeDocumentsWithLines().collectAsState(initial = emptyList())
    val customerContacts by database.contactDao().observeContactsWithRole(ContactRole.CUSTOMER.name).collectAsState(initial = emptyList())
    val supplierContacts by database.contactDao().observeContactsWithRole(ContactRole.SUPPLIER.name).collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var showForm by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(showForm) { onFormVisibilityChanged(showForm) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        if (showForm) {
            BusinessDocumentForm(
                modifier = Modifier.padding(padding),
                items = catalogItems.filter { it.isActive },
                contacts = (customerContacts + supplierContacts).distinctBy { it.contact.id },
                onBack = { showForm = false },
                onSaveDraft = { type, number, currency, note, contactId, lines ->
                    scope.launch {
                        try {
                            val activeItems = catalogItems.filter { it.isActive }.associateBy { it.id }
                            val documentId = newPositiveId()
                            val resolvedLines = lines.mapNotNull { draft ->
                                val item = draft.itemId?.let(activeItems::get)
                                val quantity = parseQuantityMicros(draft.quantityText)
                                val price = draft.priceText.toLongOrNull()
                                if (item == null || quantity == null || price == null || price < 0L) null
                                else BusinessDocumentLineEntity(
                                    id = newPositiveId(),
                                    documentId = documentId,
                                    catalogItemId = item.id,
                                    itemNameSnapshot = item.name,
                                    unitSnapshot = item.unit,
                                    quantityMicros = quantity,
                                    unitPriceBaseUnits = price
                                )
                            }
                            if (resolvedLines.size != lines.size || resolvedLines.isEmpty()) {
                                snackbar.showSnackbar(context.getString(R.string.documents_invalid))
                                return@launch
                            }
                            val createdAt = System.currentTimeMillis()
                            val dao = database.businessDocumentDao()
                            val result = dao.createDraft(
                                BusinessDocumentEntity(
                                    id = documentId,
                                    documentType = type.name,
                                    documentNumber = number,
                                    currencyCode = currency,
                                    createdAtEpochMillis = createdAt,
                                    note = note,
                                    contactId = contactId
                                ),
                                resolvedLines
                            )
                            if (result == BusinessDocumentCreateResult.SAVED) {
                                showForm = false
                                snackbar.showSnackbar(context.getString(R.string.documents_draft_saved))
                            } else {
                                val message = when (result) {
                                    BusinessDocumentCreateResult.DUPLICATE_NUMBER -> R.string.documents_duplicate_number
                                    BusinessDocumentCreateResult.ITEM_NOT_FOUND -> R.string.documents_item_missing
                                    BusinessDocumentCreateResult.EMPTY_DOCUMENT -> R.string.documents_empty
                                    else -> R.string.documents_invalid
                                }
                                snackbar.showSnackbar(context.getString(message))
                            }
                        } catch (error: Exception) {
                            if (error is CancellationException) throw error
                            snackbar.showSnackbar(context.getString(R.string.documents_save_failed))
                        }
                    }
                }
            )
        } else {
            BusinessDocumentList(
                modifier = Modifier.padding(padding),
                documents = documents,
                onCreate = { showForm = true },
                onPost = { document ->
                    scope.launch {
                        val result = database.businessDocumentDao()
                            .postDocument(document.id, System.currentTimeMillis())
                        val message = when (result) {
                            BusinessDocumentPostResult.POSTED -> R.string.documents_posted
                            BusinessDocumentPostResult.INSUFFICIENT_STOCK -> R.string.documents_insufficient_stock
                            BusinessDocumentPostResult.ALREADY_POSTED -> R.string.documents_already_posted
                            BusinessDocumentPostResult.NOT_FOUND -> R.string.documents_not_found
                            BusinessDocumentPostResult.STOCK_OVERFLOW -> R.string.documents_stock_overflow
                            else -> R.string.documents_post_failed
                        }
                        snackbar.showSnackbar(context.getString(message))
                    }
                }
            )
        }
    }
}

@Composable
private fun BusinessDocumentList(
    modifier: Modifier,
    documents: List<BusinessDocumentWithLines>,
    onCreate: () -> Unit,
    onPost: (BusinessDocumentEntity) -> Unit
) {
    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.documents_eyebrow), color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelMedium)
            Text(stringResource(R.string.documents_title), style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.documents_subtitle), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TarazaraPrimaryButton(onClick = onCreate, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.documents_new))
        }
        TarazaraSectionHeader(
            title = stringResource(R.string.documents_recent),
            subtitle = stringResource(R.string.documents_count, documents.size)
        )
        if (documents.isEmpty()) {
            TarazaraOutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.documents_empty_title), style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.documents_empty_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(documents, key = { it.document.id }) { documentWithLines ->
                    val document = documentWithLines.document
                    val total = calculateDocumentTotalExact(
                        documentWithLines.lines.map { it.quantityMicros to it.unitPriceBaseUnits }
                    )?.stripTrailingZeros()?.toPlainString() ?: "—"
                    TarazaraOutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(document.documentNumber, style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold)
                                Text(
                                    if (document.documentType == BusinessDocumentType.PURCHASE.name)
                                        stringResource(R.string.documents_purchase)
                                    else stringResource(R.string.documents_sale),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (document.status == BusinessDocumentStatus.POSTED.name)
                                    MaterialTheme.colorScheme.secondaryContainer
                                else MaterialTheme.colorScheme.tertiaryContainer
                            ) {
                                Text(
                                    if (document.status == BusinessDocumentStatus.POSTED.name)
                                        stringResource(R.string.documents_status_posted)
                                    else stringResource(R.string.documents_status_draft),
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                        document.contactDisplayNameSnapshot?.let { contactName ->
                            Text(
                                stringResource(R.string.documents_contact_snapshot, contactName),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            stringResource(R.string.documents_currency_code, document.currencyCode),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            stringResource(
                                R.string.documents_lines_summary,
                                documentWithLines.lines.size,
                                total,
                                document.currencyCode
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (document.status == BusinessDocumentStatus.DRAFT.name) {
                            TarazaraPrimaryButton(onClick = { onPost(document) }, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.documents_post_action))
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(8.dp)) }
            }
        }
    }
}

private data class DocumentLineDraft(
    val id: Long,
    val itemId: Long?,
    val quantityText: String = "1",
    val priceText: String = ""
)

@Composable
private fun BusinessDocumentForm(
    modifier: Modifier,
    items: List<CatalogItem>,
    contacts: List<ContactWithRoles>,
    onBack: () -> Unit,
    onSaveDraft: (BusinessDocumentType, String, String, String, Long?, List<DocumentLineDraft>) -> Unit
) {
    var type by rememberSaveable { mutableStateOf(BusinessDocumentType.SALE.name) }
    var number by rememberSaveable { mutableStateOf("") }
    var currency by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var selectedContactId by rememberSaveable { mutableStateOf<Long?>(null) }
    var contactMenu by remember { mutableStateOf(false) }
    LaunchedEffect(type) { selectedContactId = null }
    val requiredContactRole = if (type == BusinessDocumentType.SALE.name) ContactRole.CUSTOMER.name else ContactRole.SUPPLIER.name
    val eligibleContacts = contacts.filter { candidate -> candidate.contact.isActive && candidate.roles.any { it.role == requiredContactRole } }
    val selectedContact = eligibleContacts.firstOrNull { it.contact.id == selectedContactId }
    val lines = remember {
        mutableStateListOf(DocumentLineDraft(id = newPositiveId(), itemId = items.firstOrNull()?.id))
    }
    val validCurrency = currency.trim().matches(Regex("[A-Za-z]{3}"))
    val validLines = lines.isNotEmpty() && lines.all { line ->
        line.itemId != null && items.any { it.id == line.itemId } &&
            parseQuantityMicros(line.quantityText) != null &&
            (line.priceText.toLongOrNull()?.let { it >= 0L } == true)
    }
    val total = if (validLines) {
        calculateDocumentTotalExact(lines.map { line ->
            parseQuantityMicros(line.quantityText)!! to line.priceText.toLong()
        })?.stripTrailingZeros()?.toPlainString() ?: "—"
    } else "—"

    Column(
        modifier = modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(stringResource(R.string.documents_form_eyebrow), color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelMedium)
        Text(stringResource(R.string.documents_form_title), style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = type == BusinessDocumentType.SALE.name,
                onClick = { type = BusinessDocumentType.SALE.name },
                label = { Text(stringResource(R.string.documents_sale)) })
            FilterChip(selected = type == BusinessDocumentType.PURCHASE.name,
                onClick = { type = BusinessDocumentType.PURCHASE.name },
                label = { Text(stringResource(R.string.documents_purchase)) })
        }
        OutlinedTextField(
            value = number, onValueChange = { number = it.trimStart() },
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(stringResource(R.string.documents_number)) }
        )
        OutlinedTextField(
            value = currency, onValueChange = { currency = it.filter(Char::isLetter).take(3).uppercase(Locale.ROOT) },
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(stringResource(R.string.documents_currency)) },
            supportingText = { Text(stringResource(R.string.documents_currency_hint)) }
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.documents_contact_label), style = MaterialTheme.typography.labelLarge)
            Surface(
                modifier = Modifier.fillMaxWidth().clickable { contactMenu = true },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Text(
                    selectedContact?.contact?.displayName ?: stringResource(R.string.documents_select_contact),
                    modifier = Modifier.padding(16.dp),
                    color = if (selectedContact == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                )
            }
            DropdownMenu(expanded = contactMenu, onDismissRequest = { contactMenu = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.documents_without_contact)) },
                    onClick = { selectedContactId = null; contactMenu = false }
                )
                eligibleContacts.forEach { candidate ->
                    DropdownMenuItem(
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(candidate.contact.displayName)
                                candidate.contact.mobile?.takeIf { it.isNotBlank() }?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        },
                        onClick = { selectedContactId = candidate.contact.id; contactMenu = false }
                    )
                }
            }
            if (eligibleContacts.isEmpty()) {
                Text(
                    stringResource(R.string.documents_no_eligible_contacts),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        TarazaraSectionHeader(
            title = stringResource(R.string.documents_lines_title),
            subtitle = stringResource(R.string.documents_lines_count, lines.size)
        )
        lines.forEachIndexed { index, line ->
            key(line.id) {
                DocumentLineEditor(
                    index = index + 1,
                    line = line,
                    items = items,
                    currencyCode = currency,
                    canRemove = lines.size > 1,
                    onChange = { changed -> lines[index] = changed },
                    onRemove = { lines.removeAll { it.id == line.id } }
                )
            }
        }
        TarazaraSecondaryButton(
            onClick = {
                lines.add(DocumentLineDraft(id = newPositiveId(), itemId = items.firstOrNull()?.id))
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = items.isNotEmpty()
        ) {
            Text(stringResource(R.string.documents_add_line))
        }
        TarazaraOutlinedCard(modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.documents_total_preview), style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                stringResource(R.string.documents_total_value, total, currency.ifBlank { "—" }),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(stringResource(R.string.documents_total_precision_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        OutlinedTextField(
            value = note, onValueChange = { note = it },
            modifier = Modifier.fillMaxWidth(), minLines = 2,
            label = { Text(stringResource(R.string.documents_note)) }
        )
        TarazaraPrimaryButton(
            onClick = {
                onSaveDraft(
                    BusinessDocumentType.valueOf(type), number.trim(),
                    currency.trim(), note.trim(), selectedContactId, lines.toList()
                )
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = number.isNotBlank() && validCurrency && validLines
        ) {
            Text(stringResource(R.string.documents_save_draft))
        }
        TarazaraSecondaryButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.common_back))
        }
    }
}

@Composable
private fun DocumentLineEditor(
    index: Int,
    line: DocumentLineDraft,
    items: List<CatalogItem>,
    currencyCode: String,
    canRemove: Boolean,
    onChange: (DocumentLineDraft) -> Unit,
    onRemove: () -> Unit
) {
    var itemMenu by remember(line.id) { mutableStateOf(false) }
    val selectedItem = items.firstOrNull { it.id == line.itemId }
    val lineAmount = parseQuantityMicros(line.quantityText)?.let { quantity ->
        line.priceText.toLongOrNull()?.let { price ->
            calculateDocumentLineAmountExact(quantity, price)?.stripTrailingZeros()?.toPlainString()
        }
    }

    TarazaraOutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.documents_line_number, index),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            if (canRemove) {
                TarazaraSecondaryButton(onClick = onRemove) {
                    Text(stringResource(R.string.documents_remove_line))
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.documents_item), style = MaterialTheme.typography.labelLarge)
            Surface(
                modifier = Modifier.fillMaxWidth().clickable { itemMenu = true },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Text(
                    selectedItem?.name ?: stringResource(R.string.documents_select_item),
                    modifier = Modifier.padding(16.dp),
                    color = if (selectedItem == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                )
            }
            DropdownMenu(expanded = itemMenu, onDismissRequest = { itemMenu = false }) {
                items.forEach { item ->
                    DropdownMenuItem(
                        text = { Text(item.name) },
                        onClick = { onChange(line.copy(itemId = item.id)); itemMenu = false }
                    )
                }
            }
        }
        OutlinedTextField(
            value = line.quantityText,
            onValueChange = { onChange(line.copy(quantityText = normalizeNumericText(it))) },
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(stringResource(R.string.documents_quantity)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
        )
        TarazaraAmountField(
            value = line.priceText,
            onValueChange = { onChange(line.copy(priceText = it)) },
            label = stringResource(R.string.documents_unit_price),
            currencyLabel = currencyCode.ifBlank { "—" }
        )
        Text(
            stringResource(R.string.documents_line_total, lineAmount ?: "—"),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun normalizeNumericText(input: String): String = buildString {
    input.forEach { ch ->
        when (ch) {
            in '۰'..'۹' -> append(('0'.code + ch.code - '۰'.code).toChar())
            in '٠'..'٩' -> append(('0'.code + ch.code - '٠'.code).toChar())
            else -> if (ch in "0123456789.,٫") append(if (ch == '٫' || ch == ',') '.' else ch)
        }
    }
}

private fun parseQuantityMicros(value: String): Long? = runCatching {
    val amount = BigDecimal(value.trim())
    if (amount <= BigDecimal.ZERO) return null
    amount.setScale(6, RoundingMode.UNNECESSARY)
        .movePointRight(6)
        .longValueExact()
}.getOrNull()

private fun newPositiveId(): Long =
    (UUID.randomUUID().mostSignificantBits and Long.MAX_VALUE).coerceAtLeast(1L)
