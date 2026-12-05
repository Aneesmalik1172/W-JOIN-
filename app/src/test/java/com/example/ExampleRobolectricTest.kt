package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.OperationStatus
import com.example.data.repository.GroupManagerRepository
import com.example.domain.PhoneNumberUtils
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    assertEquals("Developed by Mr AM ♥️", context.getString(R.string.developer_credit))
  }

  @Test
  fun `offline room workflow persists numbers, target group, logs, and wipes cleanly`() = runTest {
    val rows =
      PhoneNumberUtils.parseNumbersFromText(
        "Alice, +14155550101\nBob, +14155550101\nInvalid, abc12\n+923001234567",
        "+1",
      )
    val summary = repo.importNumbers(rows, deduplicate = true)
    assertEquals(2, summary.addedValidCount)
    assertEquals(1, summary.addedInvalidCount)
    assertEquals(1, summary.skippedDuplicatesCount)

    repo.saveConfirmedTargetGroup(
      groupTitle = "Engineering Team",
      packageName = "com.whatsapp",
      adminConfirmed = true,
    )
    val activeGroup = repo.getActiveTargetGroup()
    assertNotNull(activeGroup)
    assertEquals("Engineering Team", activeGroup?.groupTitle)
    assertTrue(activeGroup?.isAdminConfirmed == true)

    val pending = repo.getPendingValidEntries()
    assertEquals(2, pending.size)
    repo.recordMemberOutcome(
      entry = pending.first(),
      groupTitle = "Engineering Team",
      newStatus = OperationStatus.SUCCESSFULLY_ADDED,
      reason = "Confirmed by admin",
    )

    val logs = repo.allOperationLogs.first()
    assertEquals(1, logs.size)
    assertEquals(OperationStatus.SUCCESSFULLY_ADDED, logs.first().status)

    val allEntries = repo.allPhoneEntries.first()
    assertFalse(allEntries.isEmpty())

    repo.wipeAllLocalData()
    assertTrue(repo.allPhoneEntries.first().isEmpty())
    assertTrue(repo.allOperationLogs.first().isEmpty())
    assertNull(repo.getActiveTargetGroup())
  }
}
