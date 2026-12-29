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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.tarazara.app.contacts.ContactEntity
import com.tarazara.app.contacts.ContactPersonType
import com.tarazara.app.contacts.ContactRole
import com.tarazara.app.contacts.ContactSaveResult
import com.tarazara.app.contacts.ContactWithRoles
import com.tarazara.app.contacts.ContactsViewModel
import com.tarazara.app.ui.components.TarazaraOutlinedCard
import com.tarazara.app.ui.components.TarazaraPrimaryButton
import com.tarazara.app.ui.components.TarazaraSecondaryButton
import com.tarazara.app.ui.components.TarazaraSectionHeader
import com.tarazara.app.ui.components.normalizeAmountInput
import com.tarazara.app.ui.components.parseWholeAmountOrNull
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun ContactsScreen(
    onFormVisibilityChanged: (Boolean) -> Unit = {},
    viewModel: ContactsViewModel = contactsViewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val contacts = uiState.contacts
    var showForm by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    val selectedContact = contacts.firstOrNull { it.contact.id == editingId }
    val snackbar = remember { SnackbarHostState() }
    var query by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(query) { viewModel.setQuery(query) }
    LaunchedEffect(showForm) { onFormVisibilityChanged(showForm) }
    LaunchedEffect(uiState.saveResult, uiState.saveFailed, uiState.actionFailed, uiState.loadFailed) {
        val message = when {
            uiState.saveResult == ContactSaveResult.SAVED -> R.string.contacts_saved
            uiState.saveResult == ContactSaveResult.INVALID_CONTACT -> R.string.contacts_invalid
            uiState.saveResult == ContactSaveResult.INVALID_ROLES -> R.string.contacts_role_required
            uiState.saveResult == ContactSaveResult.NOT_FOUND -> R.string.contacts_save_failed
            uiState.saveFailed || uiState.actionFailed || uiState.loadFailed -> R.string.contacts_save_failed
            else -> null
        }
        if (message != null) snackbar.showSnackbar(context.getString(message))
        if (uiState.saveResult == ContactSaveResult.SAVED) {
            showForm = false
            editingId = null
        }
        if (uiState.saveResult != null || uiState.saveFailed) viewModel.consumeSaveFeedback()
        if (uiState.actionFailed) viewModel.consumeActionFeedback()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        if (showForm) {
            ContactForm(
                modifier = Modifier.padding(padding),
                initial = selectedContact,
                isSaving = uiState.isSaving,
                onBack = { showForm = false; editingId = null },
                onSave = viewModel::save
            )
        } else {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(stringResource(R.string.contacts_eyebrow), style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.contacts_title), style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                    Text(stringResource(R.string.contacts_subtitle), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TarazaraPrimaryButton(
                    onClick = { editingId = null; showForm = true },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.contacts_add)) }
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(stringResource(R.string.contacts_search)) }
                )
                TarazaraSectionHeader(
                    title = stringResource(R.string.contacts_list_title),
                    subtitle = stringResource(R.string.contacts_count, contacts.size)
                )
                if (contacts.isEmpty()) {
                    TarazaraOutlinedCard {
                        Text(stringResource(R.string.contacts_empty_title), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.contacts_empty_hint), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(contacts, key = { it.contact.id }) { item ->
                            ContactCard(
                                item = item,
                                onEdit = { editingId = item.contact.id; showForm = true },
                                onActiveChange = { active -> viewModel.setActive(item.contact.id, active) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContactCard(
    item: ContactWithRoles,
    onEdit: () -> Unit,
    onActiveChange: (Boolean) -> Unit
) {
    TarazaraOutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(item.contact.displayName, style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold)
                Text(
                    if (item.contact.personType == ContactPersonType.LEGAL.name)
                        stringResource(R.string.contacts_legal) else stringResource(R.string.contacts_natural),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                item.contact.mobile?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            TarazaraSecondaryButton(onClick = onEdit) { Text(stringResource(R.string.common_edit)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item.roles.forEach { role ->
                Text(
                    when (role.role) {
                        ContactRole.CUSTOMER.name -> stringResource(R.string.contacts_role_customer)
                        ContactRole.SUPPLIER.name -> stringResource(R.string.contacts_role_supplier)
                        ContactRole.SELLER.name -> stringResource(R.string.contacts_role_seller)
                        else -> stringResource(R.string.contacts_role_other)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (item.contact.isActive) stringResource(R.string.common_active)
                else stringResource(R.string.common_inactive),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Switch(checked = item.contact.isActive, onCheckedChange = onActiveChange)
        }
    }
}

@Composable
private fun ContactForm(
    modifier: Modifier = Modifier,
    initial: ContactWithRoles?,
    isSaving: Boolean = false,
    onBack: () -> Unit,
    onSave: (ContactEntity, Set<ContactRole>) -> Unit
) {
    var personType by rememberSaveable(initial?.contact?.id) {
        mutableStateOf(initial?.contact?.personType ?: ContactPersonType.NATURAL.name)
    }
    var displayName by rememberSaveable(initial?.contact?.id) { mutableStateOf(initial?.contact?.displayName.orEmpty()) }
    var companyName by rememberSaveable(initial?.contact?.id) { mutableStateOf(initial?.contact?.companyName.orEmpty()) }
    var representative by rememberSaveable(initial?.contact?.id) { mutableStateOf(initial?.contact?.representativeName.orEmpty()) }
    var nationalId by rememberSaveable(initial?.contact?.id) { mutableStateOf(initial?.contact?.nationalId.orEmpty()) }
    var economicCode by rememberSaveable(initial?.contact?.id) { mutableStateOf(initial?.contact?.economicCode.orEmpty()) }
    var registration by rememberSaveable(initial?.contact?.id) { mutableStateOf(initial?.contact?.registrationNumber.orEmpty()) }
    var phone by rememberSaveable(initial?.contact?.id) { mutableStateOf(initial?.contact?.phone.orEmpty()) }
    var mobile by rememberSaveable(initial?.contact?.id) { mutableStateOf(initial?.contact?.mobile.orEmpty()) }
    var email by rememberSaveable(initial?.contact?.id) { mutableStateOf(initial?.contact?.email.orEmpty()) }
    var address by rememberSaveable(initial?.contact?.id) { mutableStateOf(initial?.contact?.address.orEmpty()) }
    var postalCode by rememberSaveable(initial?.contact?.id) { mutableStateOf(initial?.contact?.postalCode.orEmpty()) }
    var notes by rememberSaveable(initial?.contact?.id) { mutableStateOf(initial?.contact?.notes.orEmpty()) }
    var creditLimit by rememberSaveable(initial?.contact?.id) {
        mutableStateOf(initial?.contact?.creditLimitBaseUnits?.toString().orEmpty())
    }
    var active by rememberSaveable(initial?.contact?.id) { mutableStateOf(initial?.contact?.isActive ?: true) }
    var submitted by rememberSaveable(initial?.contact?.id) { mutableStateOf(false) }
    val roles = remember(initial?.contact?.id) {
        mutableStateListOf<String>().apply {
            addAll(initial?.roles?.map { it.role } ?: listOf(ContactRole.CUSTOMER.name))
        }
    }
    val isLegal = personType == ContactPersonType.LEGAL.name

    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TarazaraSecondaryButton(onClick = onBack) { Text(stringResource(R.string.common_back)) }
            Spacer(Modifier.height(2.dp))
            Text(
                if (initial == null) stringResource(R.string.contacts_new_title)
                else stringResource(R.string.contacts_edit_title),
                modifier = Modifier.padding(start = 12.dp),
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold
            )
        }
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                TarazaraOutlinedCard {
                    TarazaraSectionHeader(title = stringResource(R.string.contacts_person_type))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !isLegal,
                            onClick = { personType = ContactPersonType.NATURAL.name },
                            label = { Text(stringResource(R.string.contacts_natural)) }
                        )
                        FilterChip(
                            selected = isLegal,
                            onClick = { personType = ContactPersonType.LEGAL.name },
                            label = { Text(stringResource(R.string.contacts_legal)) }
                        )
                    }
                    OutlinedTextField(
                        value = displayName, onValueChange = { displayName = it },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        isError = submitted && displayName.isBlank(),
                        label = { Text(stringResource(R.string.contacts_display_name)) }
                    )
                    if (isLegal) {
                        OutlinedTextField(companyName, { companyName = it }, modifier = Modifier.fillMaxWidth(),
                            label = { Text(stringResource(R.string.contacts_company_name)) })
                        OutlinedTextField(representative, { representative = it }, modifier = Modifier.fillMaxWidth(),
                            label = { Text(stringResource(R.string.contacts_representative)) })
                        OutlinedTextField(economicCode, { economicCode = it }, modifier = Modifier.fillMaxWidth(),
                            label = { Text(stringResource(R.string.contacts_economic_code)) })
                        OutlinedTextField(registration, { registration = it }, modifier = Modifier.fillMaxWidth(),
                            label = { Text(stringResource(R.string.contacts_registration_number)) })
                    }
                    OutlinedTextField(nationalId, { nationalId = it }, modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.contacts_national_id)) })
                }
            }
            item {
                TarazaraOutlinedCard {
                    TarazaraSectionHeader(title = stringResource(R.string.contacts_roles))
                    ContactRole.entries.forEach { role ->
                        val checked = role.name in roles
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { selected ->
                                    if (selected) roles.add(role.name) else roles.remove(role.name)
                                }
                            )
                            Text(
                                when (role) {
                                    ContactRole.CUSTOMER -> stringResource(R.string.contacts_role_customer)
                                    ContactRole.SUPPLIER -> stringResource(R.string.contacts_role_supplier)
                                    ContactRole.SELLER -> stringResource(R.string.contacts_role_seller)
                                    ContactRole.OTHER -> stringResource(R.string.contacts_role_other)
                                }
                            )
                        }
                    }
                    if (submitted && roles.isEmpty()) {
                        Text(stringResource(R.string.contacts_role_required), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            item {
                TarazaraOutlinedCard {
                    TarazaraSectionHeader(title = stringResource(R.string.contacts_contact_info))
                    OutlinedTextField(mobile, { mobile = it }, modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.contacts_mobile)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                    OutlinedTextField(phone, { phone = it }, modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.contacts_phone)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                    OutlinedTextField(email, { email = it }, modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.contacts_email)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                    OutlinedTextField(address, { address = it }, modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.contacts_address)) })
                    OutlinedTextField(postalCode, { postalCode = it }, modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.contacts_postal_code)) })
                    OutlinedTextField(creditLimit, { creditLimit = normalizeAmountInput(it, maxDigits = 15) },
                        modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.contacts_credit_limit)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    OutlinedTextField(notes, { notes = it }, modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.contacts_notes)) }, minLines = 2)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.common_active), modifier = Modifier.weight(1f))
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                }
            }
        }
        TarazaraPrimaryButton(
            enabled = !isSaving,
            onClick = {
                submitted = true
                if (displayName.isNotBlank() && roles.isNotEmpty()) {
                    val now = System.currentTimeMillis()
                    val created = initial?.contact?.createdAtEpochMillis ?: now
                    onSave(
                        ContactEntity(
                            id = initial?.contact?.id ?: (UUID.randomUUID().mostSignificantBits and Long.MAX_VALUE).coerceAtLeast(1L),
                            personType = personType,
                            displayName = displayName.trim(),
                            companyName = companyName,
                            representativeName = representative,
                            nationalId = nationalId,
                            economicCode = economicCode,
                            registrationNumber = registration,
                            phone = phone,
                            mobile = mobile,
                            email = email,
                            address = address,
                            postalCode = postalCode,
                            notes = notes,
                            creditLimitBaseUnits = parseWholeAmountOrNull(creditLimit),
                            isActive = active,
                            createdAtEpochMillis = created,
                            updatedAtEpochMillis = now
                        ),
                        roles.mapNotNull { runCatching { ContactRole.valueOf(it) }.getOrNull() }.toSet()
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.contacts_save)) }
    }
}
