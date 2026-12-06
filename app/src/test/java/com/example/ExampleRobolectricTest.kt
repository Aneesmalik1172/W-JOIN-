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
    assertEquals("W JOIN", context.getString(R.string.app_name))
    assertEquals("Developed by Mr AM ♥️", context.getString(R.string.developer_credit))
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

  @Test
  fun `automation controller clamps speed and separates resume vs restart`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val controller = com.example.service.AutomationController(context, repo)

    controller.setStepDelayMs(50L)
    assertEquals(150L, controller.stepDelayMs.value)

    controller.setStepDelayMs(350L)
    assertEquals(350L, controller.stepDelayMs.value)

    repo.pasteAndArrangeNumbers("+923001112233\n+923004445566", "+92")
    val entries = repo.getPendingValidEntries()
    repo.markEntryOutcome(entries[0], "Test Group", OperationStatus.SELECTED, "Selected")
    val remainingBeforeResume = repo.getPendingValidEntries()
    assertEquals(1, remainingBeforeResume.size)
    assertEquals(2, remainingBeforeResume.first().orderIndex)

    repo.resetAllToPending()
    val resetEntries = repo.getPendingValidEntries()
    assertEquals(2, resetEntries.size)
    assertEquals(1, resetEntries.first().orderIndex)
  }

  @Test
  fun `uid keys, global keys, one-time redemption, pro flag, and admin password work offline`() = runTest {
    val uidA = com.example.domain.CreditKeyEngine.generateUniqueUid()
    val uidB = com.example.domain.CreditKeyEngine.generateUniqueUid()
    assertTrue(uidA != uidB)
    assertTrue(uidA.startsWith("WJ-"))

    // Admin password check
    assertTrue(com.example.domain.CreditKeyEngine.verifyAdminPassword("aneesmalik1172"))
    assertTrue(!com.example.domain.CreditKeyEngine.verifyAdminPassword("wrongpass"))

    // UID-bound key with Pro
    val keyForA1 = com.example.domain.CreditKeyEngine.generateKey(uidA, credits = 60, isPro = true)
    val keyForA2 = com.example.domain.CreditKeyEngine.generateKey(uidA, credits = 60, isPro = true)
    assertTrue(keyForA1 != keyForA2) // Unique per generation

    val decodedOnA = com.example.domain.CreditKeyEngine.verifyAndDecodeKey(keyForA1, uidA)
    assertTrue(decodedOnA is com.example.domain.KeyDecodeResult.Valid)
    val validA = decodedOnA as com.example.domain.KeyDecodeResult.Valid
    assertEquals(60, validA.credits)
    assertTrue(validA.isPro)

    // Rejected on uidB
    val decodedOnB = com.example.domain.CreditKeyEngine.verifyAndDecodeKey(keyForA1, uidB)
    assertTrue(decodedOnB is com.example.domain.KeyDecodeResult.Invalid)

    // Universal key works on both uidA and uidB
    val globalKey = com.example.domain.CreditKeyEngine.generateKey(null, credits = 100, isPro = false)
    val globalOnB = com.example.domain.CreditKeyEngine.verifyAndDecodeKey(globalKey, uidB)
    assertTrue(globalOnB is com.example.domain.KeyDecodeResult.Valid)
    assertEquals(100, (globalOnB as com.example.domain.KeyDecodeResult.Valid).credits)

    // One-time redemption check in Room
    assertTrue(!repo.isKeyRedeemed(validA.normalizedKey))
    repo.markKeyRedeemed(validA.normalizedKey, validA.credits, validA.isPro)
    assertTrue(repo.isKeyRedeemed(validA.normalizedKey))
  }

  @Test
  fun `optional batch limit stops at target count and preserves remaining pending numbers`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val controller = com.example.service.AutomationController(context, repo)

    repo.pasteAndArrangeNumbers("+923001112233\n+923004445566\n+923007778899", "+92")
    val entries = repo.getPendingValidEntries()
    assertEquals(3, entries.size)

    controller.seedBatchQueueForTest(
      pending = entries,
      credits = 25,
      batchLimit = 2,
      groupTitle = "Test Group",
    )
    assertEquals(2, controller.activeBatchCap)

    val firstContinue = controller.recordCurrentNumberResult(OperationStatus.SELECTED, "Selected")
    assertTrue(firstContinue)
    val secondContinue = controller.recordCurrentNumberResult(OperationStatus.SELECTED, "Selected")
    assertTrue(!secondContinue)
    assertEquals(
      com.example.data.local.AutomationStep.CLICK_CONFIRM_ADD,
      controller.state.value.step,
    )

    val remainingPending = repo.getPendingValidEntries()
    assertEquals(1, remainingPending.size)
    assertEquals(3, remainingPending.first().orderIndex)
  }

  @Test
  fun `hidden support whatsapp number resource and floating bubble preference work`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("923462455545", context.getString(R.string.support_whatsapp_number))

    val prefs = com.example.data.preferences.UserPreferencesRepository(context)
    prefs.setShowFloatingBubble(false)
    assertTrue(!prefs.settingsFlow.first().showFloatingBubble)
    prefs.setShowFloatingBubble(true)
    assertTrue(prefs.settingsFlow.first().showFloatingBubble)

    assertEquals(
      com.example.system.WhatsAppDetector.AccessibilityState.DISABLED,
      com.example.system.WhatsAppDetector.inspectAccessibilityState(context),
    )
  }
}
