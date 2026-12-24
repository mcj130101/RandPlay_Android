package com.mcj130101.randplayer.data

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mcj130101.randplayer.data.local.AppDatabase
import com.mcj130101.randplayer.data.local.SecureCredentialStore
import com.mcj130101.randplayer.data.local.entity.SourceType
import com.mcj130101.randplayer.data.local.entity.SyncStatus
import com.mcj130101.randplayer.data.local.entity.VideoSourceEntity
import com.mcj130101.randplayer.data.repository.SourceRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SourceRepositoryTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    private val store = SecureCredentialStore(context)
    private val repository = SourceRepository(db.videoSourceDao(), db.syncLogDao(), { store })

    @After
    fun tearDown() {
        store.deleteCredential("test-a")
        store.deleteCredential("test-b")
        db.close()
    }

    @Test
    fun deletingASourceRemovesOnlyItsOwnCredential() = runBlocking {
        store.saveCredential("test-a", "user", "secret", "HOME")
        store.saveCredential("test-b", "other", "secret2", null)
        repository.insertSource(source("a", "test-a"))
        repository.insertSource(source("b", "test-b"))

        repository.deleteSource("a")

        assertNull(repository.getSourceById("a"))
        assertNull(store.getCredential("test-a"))
        assertNotNull(repository.getSourceById("b"))
        assertEquals("secret2", store.getCredential("test-b")?.password)
    }

    private fun source(id: String, credentialId: String) = VideoSourceEntity(
        id = id, name = id, type = SourceType.SMB, location = "server/share",
        credentialId = credentialId, recursive = true, enabled = true, createdAt = 0L,
        lastSyncAt = null, lastSyncStatus = SyncStatus.IDLE, lastSyncError = null
    )
}
