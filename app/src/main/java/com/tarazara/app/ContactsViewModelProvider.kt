package com.tarazara.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tarazara.app.contacts.ContactsViewModel

/** Resolves the contacts screen ViewModel from the application composition root. */
@Composable
fun contactsViewModel(): ContactsViewModel {
    val application = LocalContext.current.applicationContext as TarazaraApplication
    return viewModel(factory = application.appContainer.contactsViewModelFactory)
}
