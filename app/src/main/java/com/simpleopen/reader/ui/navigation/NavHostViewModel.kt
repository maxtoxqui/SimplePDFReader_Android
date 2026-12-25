package com.simpleopen.reader.ui.navigation

import android.net.Uri
import androidx.lifecycle.ViewModel
import com.simpleopen.reader.data.DocumentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/** Gives the nav host access to the library so externally opened files are recorded as recents. */
@HiltViewModel
class NavHostViewModel @Inject constructor(
    private val repository: DocumentRepository
) : ViewModel() {
    suspend fun recordOpened(uri: Uri) {
        repository.openAndRecordDocument(uri)
    }
}
