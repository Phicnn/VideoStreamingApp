package com.yourname.app.c7

import com.yourname.app.data.archive.ArchiveEntry
import com.yourname.app.ui.archive.ArchiveMyListActivity
import java.io.IOException

/** Only the second read fails; the first read is the application's real Room query. */
class C7MyListActivity : ArchiveMyListActivity() {
    var favoriteReads = 0
        private set

    override suspend fun loadFavorites(): List<ArchiveEntry> {
        favoriteReads++
        if (favoriteReads == 2) throw IOException("C7 injected favorites reload failure")
        return super.loadFavorites()
    }
}
