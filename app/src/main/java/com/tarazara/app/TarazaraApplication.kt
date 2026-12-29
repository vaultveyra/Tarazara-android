package com.tarazara.app

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.tarazara.app.catalog.CatalogRepository
import com.tarazara.app.catalog.CatalogViewModel
import com.tarazara.app.catalog.CatalogViewModelFactory
import com.tarazara.app.contacts.ContactRepository
import com.tarazara.app.contacts.ContactsViewModelFactory
import com.tarazara.app.data.TarazaraDatabase

/**
 * Application composition root.
 *
 * Platform objects and database construction stay outside the UI layer.
 * Feature ViewModels receive repositories through explicit factories.
 */
class TarazaraApplication : Application() {
    lateinit var appContainer: TarazaraAppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        appContainer = TarazaraAppContainer(this)
    }
}

class TarazaraAppContainer(application: Application) {
    private val database by lazy { TarazaraDatabase.getInstance(application) }

    private val catalogRepository by lazy {
        CatalogRepository(
            dao = database.catalogItemDao(),
            optionDao = database.catalogOptionDao()
        )
    }

    val catalogViewModelFactory: ViewModelProvider.Factory by lazy {
        CatalogViewModelFactory(catalogRepository)
    }

    private val contactRepository by lazy {
        ContactRepository(database.contactDao())
    }

    val contactsViewModelFactory: ViewModelProvider.Factory by lazy {
        ContactsViewModelFactory(contactRepository)
    }
}
