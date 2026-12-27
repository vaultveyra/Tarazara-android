package com.tarazara.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

private enum class HomeSection { CATALOG, INVENTORY, DOCUMENTS, CONTACTS, FINANCE, TREASURY }

@Composable
fun TarazaraHomeApp() {
    var selectedSection by rememberSaveable { mutableStateOf(HomeSection.CATALOG.name) }
    var catalogFormOpen by rememberSaveable { mutableStateOf(false) }
    var documentFormOpen by rememberSaveable { mutableStateOf(false) }
    var contactFormOpen by rememberSaveable { mutableStateOf(false) }
    var financeFormOpen by rememberSaveable { mutableStateOf(false) }
    var treasuryFormOpen by rememberSaveable { mutableStateOf(false) }
    val section = HomeSection.valueOf(selectedSection)

    Scaffold(
        bottomBar = {
            if (!catalogFormOpen && !documentFormOpen && !contactFormOpen && !financeFormOpen && !treasuryFormOpen) {
                NavigationBar {
                    NavigationBarItem(
                        selected = section == HomeSection.CATALOG,
                        onClick = { selectedSection = HomeSection.CATALOG.name },
                        icon = { Text("▦") },
                        label = { Text(stringResource(R.string.home_catalog_tab)) }
                    )
                    NavigationBarItem(
                        selected = section == HomeSection.INVENTORY,
                        onClick = { selectedSection = HomeSection.INVENTORY.name },
                        icon = { Text("⇄") },
                        label = { Text(stringResource(R.string.home_inventory_tab)) }
                    )
                    NavigationBarItem(
                        selected = section == HomeSection.DOCUMENTS,
                        onClick = { selectedSection = HomeSection.DOCUMENTS.name },
                        icon = { Text("▤") },
                        label = { Text(stringResource(R.string.home_documents_tab)) }
                    )
                    NavigationBarItem(
                        selected = section == HomeSection.CONTACTS,
                        onClick = { selectedSection = HomeSection.CONTACTS.name },
                        icon = { Text("♙") },
                        label = { Text(stringResource(R.string.home_contacts_tab)) }
                    )
                    NavigationBarItem(
                        selected = section == HomeSection.FINANCE,
                        onClick = { selectedSection = HomeSection.FINANCE.name },
                        icon = { Text("◈") },
                        label = { Text(stringResource(R.string.home_finance_tab)) }
                    )
                }
            }
        }
    ) { contentPadding ->
        Box(Modifier.padding(contentPadding)) {
            when (section) {
                HomeSection.CATALOG -> TarazaraCatalogApp(
                    onFormVisibilityChanged = { catalogFormOpen = it }
                )
                HomeSection.INVENTORY -> InventoryLedgerScreen()
                HomeSection.DOCUMENTS -> BusinessDocumentsScreen(
                    onFormVisibilityChanged = { documentFormOpen = it }
                )
                HomeSection.CONTACTS -> ContactsScreen(
                    onFormVisibilityChanged = { contactFormOpen = it }
                )
                HomeSection.FINANCE -> FinancialTransactionsScreen(
                    onFormVisibilityChanged = { financeFormOpen = it },
                    onOpenTreasury = { selectedSection = HomeSection.TREASURY.name }
                )
                HomeSection.TREASURY -> TreasuryScreen(
                    onBack = { selectedSection = HomeSection.FINANCE.name },
                    onFormVisibilityChanged = { treasuryFormOpen = it }
                )
            }
        }
    }
}
