package com.tarazara.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tarazara.app.catalog.CatalogViewModel

/** Resolves the screen ViewModel from the application composition root. */
@Composable
fun catalogViewModel(): CatalogViewModel {
    val application = LocalContext.current.applicationContext as TarazaraApplication
    return viewModel(factory = application.appContainer.catalogViewModelFactory)
}
