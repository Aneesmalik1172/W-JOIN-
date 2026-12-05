package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.OperationStatus
import com.example.data.repository.GroupManagerRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  private lateinit var db: AppDatabase
  private lateinit var repo: GroupManagerRepository

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db =
      Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    repo = GroupManagerRepository(db)
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun `app name and developer credit match specification`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("GroupFlow Admin", context.getString(R.string.app_name))
    assertEquals("Developed by Mr AM ♥♥️".replace("♥♥️", "♥️"), context.getString(R.string.developer_credit))
  }

  @Test
  fun `paste arrange, target group, stop-resume queue, and wipe work offline`() = runTest {
    val arrangeResult =
      repo.pasteAndArrangeNumbers(
        rawBatchText = "+923001234567, +923011234567\n+923001234567\nbad12",
        defaultCountryCode = "+92",
      )
    assertEquals(2, arrangeResult.addedValidCount)
    assertEquals(1, arrangeResult.duplicateSkippedCount)
    assertEquals(1, arrangeResult.invalidCount)

    repo.saveTargetGroup("Friends Group", "com.whatsapp")
    val group = repo.getTargetGroup()
    assertNotNull(group)
    assertEquals("Friends Group", group?.groupTitle)

    val pending = repo.getPendingValidEntries()
    assertEquals(2, pending.size)
    assertEquals(1, pending[0].orderIndex)
    assertEquals(2, pending[1].orderIndex)

    // Simulate selecting #1 then stopping before #2
    repo.markEntryOutcome(pending[0], "Friends Group", OperationStatus.SELECTED, "Selected")
    val remaining = repo.getPendingValidEntries()
    assertEquals(1, remaining.size)
    assertEquals(2, remaining[0].orderIndex)

    // Confirm final Add Members
    repo.commitAllSelectedAsAdded("Friends Group")
    val allEntries = repo.allPhoneEntries.first()
    assertEquals(OperationStatus.ADDED, allEntries.first { it.orderIndex == 1 }.status)

    val logs = repo.allOperationLogs.first()
    assertEquals(2, logs.size)

    repo.wipeAllLocalData()
    assertTrue(repo.allPhoneEntries.first().isEmpty())
    assertTrue(repo.allOperationLogs.first().isEmpty())
    assertNull(repo.getTargetGroup())
  }
}
