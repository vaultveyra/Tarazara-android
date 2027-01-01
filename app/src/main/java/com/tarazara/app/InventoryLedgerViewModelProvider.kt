package com.tarazara.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tarazara.app.inventory.InventoryLedgerViewModel

@Composable
fun inventoryLedgerViewModel(): InventoryLedgerViewModel {
    val application = LocalContext.current.applicationContext as TarazaraApplication
    return viewModel(factory = application.appContainer.inventoryLedgerViewModelFactory)
}
