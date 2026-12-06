package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.example.GroupFlowApplication
import com.example.data.local.AutomationStep
import com.example.data.local.OperationStatus
import com.example.system.WhatsAppDetector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class WhatsAppAccessibilityService : AccessibilityService() {

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private var driverJob: Job? = null
  private var stepAttempts = 0
  private var lastStep: AutomationStep = AutomationStep.IDLE
  private var triedGroupInfoFallback = false

  private val controller: AutomationController
    get() = (application as GroupFlowApplication).automationController

  override fun onServiceConnected() {
    runCatching {
      super.onServiceConnected()
      instance = this
      if (controller.state.value.isRunning) {
        ensureDriverRunning()
      }
    }
  }

  override fun onAccessibilityEvent(event: AccessibilityEvent?) {
    runCatching {
      val pkg = event?.packageName?.toString() ?: rootInActiveWindow?.packageName?.toString()
      if (!isWhatsAppPackage(pkg)) {
        return
      }
      if (controller.state.value.isRunning) {
        ensureDriverRunning()
      }
    }
  }

  fun nudge() {
    runCatching {
      if (controller.state.value.isRunning) {
        ensureDriverRunning()
      }
    }
  }

  fun isWhatsAppCurrentlyVisible(): Boolean {
    return runCatching {
      val activePkg = rootInActiveWindow?.packageName?.toString()
      if (isWhatsAppPackage(activePkg)) return true
      collectWhatsAppRoots().isNotEmpty()
    }.getOrDefault(false)
  }

  private fun isWhatsAppPackage(pkg: String?): Boolean {
    return pkg == WhatsAppDetector.PACKAGE_WHATSAPP ||
      pkg == WhatsAppDetector.PACKAGE_WHATSAPP_BUSINESS
  }

  /**
   * Collects ALL visible WhatsApp window roots (including ListPopupWindow overflow menus and
   * confirmation AlertDialogs that live in separate AccessibilityWindows or report null packageName).
   */
  private fun collectWhatsAppRoots(): List<AccessibilityNodeInfo> {
    val roots = mutableListOf<AccessibilityNodeInfo>()
    val seenHashes = HashSet<Int>()

    val activeRoot = runCatching { rootInActiveWindow }.getOrNull()
    val interactiveWindows =
      runCatching { windows }.getOrNull().orEmpty().sortedByDescending { win ->
        when (win.type) {
          AccessibilityWindowInfo.TYPE_SYSTEM -> 3
          AccessibilityWindowInfo.TYPE_APPLICATION -> if (win.isFocused || win.isActive) 2 else 1
          else -> 0
        }
      }

    val whatsAppIsForeground =
      isWhatsAppPackage(activeRoot?.packageName?.toString()) ||
        interactiveWindows.any { win ->
          isWhatsAppPackage(runCatching { win.root?.packageName?.toString() }.getOrNull())
        }

    for (win in interactiveWindows) {
      val r = runCatching { win.root }.getOrNull() ?: continue
      val winPkg = runCatching { r.packageName?.toString() }.getOrNull()
      val isPopupInForegroundSession =
        whatsAppIsForeground &&
          winPkg.isNullOrBlank() &&
          (win.type == AccessibilityWindowInfo.TYPE_APPLICATION ||
            win.type == AccessibilityWindowInfo.TYPE_SYSTEM)
      if (isWhatsAppPackage(winPkg) || isPopupInForegroundSession) {
        val id = System.identityHashCode(r)
        if (seenHashes.add(id)) roots.add(r)
      }
    }

    if (activeRoot != null && isWhatsAppPackage(runCatching { activeRoot.packageName?.toString() }.getOrNull())) {
      val activeId = System.identityHashCode(activeRoot)
      if (seenHashes.add(activeId) && roots.none { it == activeRoot }) {
        roots.add(activeRoot)
      }
    }
    return roots
  }

  private fun ensureDriverRunning() {
    if (driverJob?.isActive == true) return
    driverJob =
      serviceScope.launch {
        try {
          delay(200)
          while (controller.state.value.isRunning) {
            val stepDelay = controller.stepDelayMs.value.coerceIn(150L, 5000L)
            try {
              val roots = collectWhatsAppRoots()
              if (roots.isNotEmpty()) {
                processCurrentStep(roots, stepDelay)
              }
            } catch (t: Throwable) {
              if (t is kotlinx.coroutines.CancellationException) throw t
              // Guard against transient window/node detachments so AccessibilityService never crashes
            }
            delay(stepDelay)
          }
        } catch (t: Throwable) {
          if (t is kotlinx.coroutines.CancellationException) throw t
        } finally {
          driverJob = null
        }
      }
  }

  override fun onInterrupt() {
    runCatching { controller.stopAutomation(byUser = false) }
  }

  override fun onUnbind(intent: android.content.Intent?): Boolean {
    runCatching {
      driverJob?.cancel()
      if (instance === this) instance = null
    }
    return super.onUnbind(intent)
  }

  override fun onDestroy() {
    runCatching {
      if (instance === this) instance = null
      driverJob?.cancel()
      serviceScope.cancel()
    }
    super.onDestroy()
  }

  private suspend fun processCurrentStep(
    roots: List<AccessibilityNodeInfo>,
    stepDelay: Long,
  ) {
    val state = controller.state.value
    if (!state.isRunning) return

    if (state.step != lastStep) {
      lastStep = state.step
      stepAttempts = 0
      if (
        state.step == AutomationStep.CLICK_HOME_SEARCH ||
          state.step == AutomationStep.CLICK_THREE_DOT_MENU
      ) {
        triedGroupInfoFallback = false
      }
    } else {
      stepAttempts++
    }

    val primaryRoot = roots.lastOrNull() ?: roots.first()
    when (state.step) {
      AutomationStep.LAUNCHING_WHATSAPP,
      AutomationStep.CLICK_HOME_SEARCH -> handleClickHomeSearch(roots, primaryRoot, state.targetGroupTitle)
      AutomationStep.TYPE_GROUP_NAME -> handleTypeGroupName(roots, primaryRoot, state.targetGroupTitle, stepDelay)
      AutomationStep.OPEN_GROUP_CHAT -> handleOpenGroupChat(roots, primaryRoot, state.targetGroupTitle, stepDelay)
      AutomationStep.CLICK_THREE_DOT_MENU -> handleClickThreeDotMenu(roots, primaryRoot, state.targetGroupTitle)
      AutomationStep.CLICK_ADD_MEMBERS -> handleClickAddMembers(roots, stepDelay)
      AutomationStep.OPEN_MEMBER_SEARCH -> handleOpenMemberSearch(roots)
      AutomationStep.TYPE_MEMBER_NUMBER -> handleTypeMemberNumber(roots, stepDelay)
      AutomationStep.SELECT_MEMBER_CIRCLE -> handleSelectMemberCircle(roots, stepDelay)
      AutomationStep.CLICK_CONFIRM_ADD -> handleClickConfirmAdd(roots, stepDelay)
      else -> Unit
    }
  }

  private fun syncIfAlreadyInsideTargetFlow(
    roots: List<AccessibilityNodeInfo>,
    groupTitle: String,
  ): Boolean {
    if (roots.any { isOnAddMembersPickerScreen(it) }) {
      val hasEdit = roots.any { findTopSearchEditText(it) != null }
      if (hasEdit) {
        val entry = controller.state.value.currentEntry
        if (entry != null) {
          controller.updateStep(
            AutomationStep.TYPE_MEMBER_NUMBER,
            "Entering #${entry.orderIndex}: ${entry.normalizedNumber}",
          )
        } else {
          controller.updateStep(AutomationStep.CLICK_CONFIRM_ADD, "Tapping green Add members button...")
        }
      } else {
        controller.updateStep(AutomationStep.OPEN_MEMBER_SEARCH, "Opening member search...")
      }
      return true
    }

    if (findMenuOrButtonAddMembers(roots) != null) {
      controller.updateStep(AutomationStep.CLICK_ADD_MEMBERS, "Tapping Add Members...")
      return true
    }

    if (roots.any { isTargetChatToolbarVisible(it, groupTitle) }) {
      controller.updateStep(
        AutomationStep.CLICK_THREE_DOT_MENU,
        "Inside \"$groupTitle\" · Tapping 3 dots (⋮)...",
      )
      return true
    }
    return false
  }

  private fun handleClickHomeSearch(
    roots: List<AccessibilityNodeInfo>,
    primaryRoot: AccessibilityNodeInfo,
    groupTitle: String,
  ) {
    if (syncIfAlreadyInsideTargetFlow(roots, groupTitle)) return

    if (roots.any { findTopSearchEditText(it) != null }) {
      controller.updateStep(AutomationStep.TYPE_GROUP_NAME, "Typing \"$groupTitle\"...")
      return
    }

    val searchNode =
      roots.firstNotNullOfOrNull { r ->
        findNodeByViewIdSuffix(r, "menuitem_search")
          ?: findNodeByViewIdSuffix(r, "search_bar")
          ?: findNodeByViewIdSuffix(r, "my_search_bar")
          ?: findNodeByViewIdSuffix(r, "search_holder")
          ?: findNodeByContentDescOrTextContains(
            r,
            listOf("Ask Meta AI or Search", "Search"),
            maxBottomPx = 480,
          )
      }

    if (searchNode != null && clickNodeOrCenter(searchNode)) {
      controller.updateStep(AutomationStep.TYPE_GROUP_NAME, "Typing \"$groupTitle\"...")
    } else if (stepAttempts > 14) {
      controller.stopWithError("Could not find WhatsApp Search bar. Open WhatsApp Home & Resume.")
    }
  }

  private suspend fun handleTypeGroupName(
    roots: List<AccessibilityNodeInfo>,
    primaryRoot: AccessibilityNodeInfo,
    groupTitle: String,
    stepDelay: Long,
  ) {
    if (syncIfAlreadyInsideTargetFlow(roots, groupTitle)) return

    val editText = roots.firstNotNullOfOrNull { findTopSearchEditText(it) }
    if (editText != null) {
      val currentTxt = editText.text?.toString()?.trim().orEmpty()
      if (!currentTxt.equals(groupTitle, ignoreCase = true)) {
        focusAndSetText(editText, groupTitle)
        delay(maxOf(stepDelay, 420L))
      }
      controller.updateStep(AutomationStep.OPEN_GROUP_CHAT, "Searching for \"$groupTitle\"...")
    } else if (stepAttempts > 6) {
      controller.updateStep(AutomationStep.CLICK_HOME_SEARCH, "Retrying Search bar...")
    }
  }

  private suspend fun handleOpenGroupChat(
    roots: List<AccessibilityNodeInfo>,
    primaryRoot: AccessibilityNodeInfo,
    groupTitle: String,
    stepDelay: Long,
  ) {
    if (syncIfAlreadyInsideTargetFlow(roots, groupTitle)) return

    val editText = roots.firstNotNullOfOrNull { findTopSearchEditText(it) }
    if (editText != null) {
      val typed = editText.text?.toString()?.trim().orEmpty()
      val looksLikePlaceholder =
        typed.isEmpty() ||
          typed.equals("Search", ignoreCase = true) ||
          typed.contains("ask meta ai", ignoreCase = true)
      if (looksLikePlaceholder && stepAttempts >= 2) {
        controller.updateStep(AutomationStep.TYPE_GROUP_NAME, "Re-typing \"$groupTitle\"...")
        return
      }
    }

    val targetRow =
      roots.firstNotNullOfOrNull { r -> findGroupSearchResultRow(r, editText, groupTitle) }
    if (targetRow != null && clickNodeOrCenter(targetRow)) {
      delay(maxOf(stepDelay, 450L))
      controller.updateStep(
        AutomationStep.CLICK_THREE_DOT_MENU,
        "Opening \"$groupTitle\" · Tapping 3 dots (⋮)...",
      )
    } else if (stepAttempts > 15) {
      controller.stopWithError("Group \"$groupTitle\" not found in WhatsApp search results.")
    }
  }

  private fun handleClickThreeDotMenu(
    roots: List<AccessibilityNodeInfo>,
    primaryRoot: AccessibilityNodeInfo,
    groupTitle: String,
  ) {
    if (roots.any { isOnAddMembersPickerScreen(it) }) {
      controller.updateStep(AutomationStep.OPEN_MEMBER_SEARCH, "Opening member search...")
      return
    }
    if (findMenuOrButtonAddMembers(roots) != null) {
      controller.updateStep(AutomationStep.CLICK_ADD_MEMBERS, "Tapping Add Members...")
      return
    }

    val titleNode =
      roots.firstNotNullOfOrNull { r ->
        findNodeByViewIdSuffix(r, "conversation_contact_name")
          ?: findTopToolbarTitleNode(r, groupTitle)
      }
    if (titleNode != null) {
      val visibleTitle = titleNode.text?.toString()?.trim().orEmpty()
      if (visibleTitle.isNotEmpty() && !visibleTitle.contains(groupTitle, ignoreCase = true)) {
        controller.stopWithError("Wrong chat opened (\"$visibleTitle\" != \"$groupTitle\"). Stopped safely.")
        return
      }
    }

    val overflowBtn = roots.firstNotNullOfOrNull { findThreeDotOverflowButton(it) }
    if (overflowBtn != null && clickNodeOrCenter(overflowBtn)) {
      controller.updateStep(AutomationStep.CLICK_ADD_MEMBERS, "Tapping Add Members in menu...")
      return
    }

    if (stepAttempts > 10) {
      controller.stopWithError("Could not find top-right 3-dot (⋮) button inside \"$groupTitle\".")
    }
  }

  private suspend fun handleClickAddMembers(
    roots: List<AccessibilityNodeInfo>,
    stepDelay: Long,
  ) {
    if (roots.any { isOnAddMembersPickerScreen(it) }) {
      controller.updateStep(AutomationStep.OPEN_MEMBER_SEARCH, "Opening member search...")
      return
    }

    // Search ALL WhatsApp windows (including ListPopupWindow menu!) for "Add members"
    val addMembersNode = findMenuOrButtonAddMembers(roots)
    if (addMembersNode != null) {
      val tapped =
        if (stepAttempts % 2 == 0) {
          tapCenterGesture(addMembersNode) || clickNodeOrCenter(addMembersNode)
        } else {
          clickNodeOrCenter(addMembersNode) || tapCenterGesture(addMembersNode)
        }
      if (tapped) {
        delay(maxOf(stepDelay, 480L))
        val postRoots = collectWhatsAppRoots()
        val menuStillOpen = findMenuOrButtonAddMembers(postRoots) != null
        val pickerOpen = postRoots.any { isOnAddMembersPickerScreen(it) }
        if (pickerOpen || !menuStillOpen) {
          controller.updateStep(AutomationStep.OPEN_MEMBER_SEARCH, "Opening member search...")
        }
        return
      }
    }

    // Fallback for WhatsApp variants where "Add members" is inside "Group info"
    if (!triedGroupInfoFallback && stepAttempts >= 4) {
      val groupInfoMenuItem =
        roots.firstNotNullOfOrNull { findNodeByTextExact(it, listOf("Group info", "Group settings")) }
      if (groupInfoMenuItem != null && (tapCenterGesture(groupInfoMenuItem) || clickNodeOrCenter(groupInfoMenuItem))) {
        triedGroupInfoFallback = true
        delay(maxOf(stepDelay, 400L))
        return
      }
    }

    if (triedGroupInfoFallback) {
      val scrollable = roots.firstNotNullOfOrNull { findVerticalScrollableContainer(it) }
      if (scrollable != null && stepAttempts < 9) {
        scrollable.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
        return
      }
    }

    // Only re-tap 3-dot button if the popup menu is NOT currently open
    val anyMenuVisible =
      roots.any { findNodeByTextExact(it, listOf("Group info", "Mute notifications", "Group media")) != null }
    if (!triedGroupInfoFallback && !anyMenuVisible && stepAttempts == 3) {
      roots.firstNotNullOfOrNull { findThreeDotOverflowButton(it) }?.let { clickNodeOrCenter(it) }
      return
    }

    if (stepAttempts >= 14) {
      controller.stopWithError("Add Members option not found. Verify you are an admin of this group.")
    }
  }

  private fun handleOpenMemberSearch(roots: List<AccessibilityNodeInfo>) {
    // If 3-dot popup menu is still visible on screen, go back and tap "Add members" cleanly
    if (findMenuOrButtonAddMembers(roots) != null && roots.none { isOnAddMembersPickerScreen(it) }) {
      controller.updateStep(AutomationStep.CLICK_ADD_MEMBERS, "Tapping Add Members in menu...")
      return
    }

    val existingEdit = roots.firstNotNullOfOrNull { findTopSearchEditText(it) }
    if (existingEdit != null) {
      val entry = controller.state.value.currentEntry
      if (entry == null) {
        controller.updateStep(AutomationStep.CLICK_CONFIRM_ADD, "Tapping green Add members button...")
      } else {
        controller.updateStep(
          AutomationStep.TYPE_MEMBER_NUMBER,
          "Entering #${entry.orderIndex}: ${entry.normalizedNumber}",
        )
      }
      return
    }

    val searchBtn =
      roots.firstNotNullOfOrNull { r ->
        findNodeByViewIdSuffix(r, "menuitem_search")
          ?: findNodeByContentDescOrTextContains(r, listOf("Search"), maxBottomPx = 420)
      }
    if (searchBtn != null && clickNodeOrCenter(searchBtn)) {
      val entry = controller.state.value.currentEntry
      controller.updateStep(
        AutomationStep.TYPE_MEMBER_NUMBER,
        "Entering #${entry?.orderIndex ?: 1}: ${entry?.normalizedNumber.orEmpty()}",
      )
    } else if (stepAttempts > 12) {
      controller.stopWithError("Could not open search bar inside Add Members screen.")
    }
  }

  private suspend fun handleTypeMemberNumber(
    roots: List<AccessibilityNodeInfo>,
    stepDelay: Long,
  ) {
    val entry = controller.state.value.currentEntry
    if (entry == null) {
      controller.updateStep(AutomationStep.CLICK_CONFIRM_ADD, "Tapping green Add members button...")
      return
    }

    val editText = roots.firstNotNullOfOrNull { findTopSearchEditText(it) }
    if (editText == null) {
      controller.updateStep(AutomationStep.OPEN_MEMBER_SEARCH, "Opening member search...")
      return
    }

    val currentText = editText.text?.toString()?.trim().orEmpty()
    if (!currentText.equals(entry.normalizedNumber, ignoreCase = true)) {
      clearAndSetText(editText, entry.normalizedNumber)
      delay(maxOf(stepDelay, 420L))
    }

    controller.updateStep(
      AutomationStep.SELECT_MEMBER_CIRCLE,
      "Selecting #${entry.orderIndex}: ${entry.normalizedNumber}",
    )
  }

  private suspend fun handleSelectMemberCircle(
    roots: List<AccessibilityNodeInfo>,
    stepDelay: Long,
  ) {
    val entry = controller.state.value.currentEntry
    if (entry == null) {
      controller.updateStep(AutomationStep.CLICK_CONFIRM_ADD, "Tapping green Add members button...")
      return
    }

    val allNodes = roots.flatMap { collectAllNodes(it) }
    val notFound =
      allNodes.any { node ->
        if (!node.isVisibleToUser) return@any false
        val txt = node.text?.toString()?.lowercase().orEmpty()
        txt.contains("no results found") ||
          txt.contains("isn't on whatsapp") ||
          txt.contains("not on whatsapp")
      }
    if (notFound) {
      controller.recordCurrentNumberResult(
        OperationStatus.NOT_FOUND,
        "Contact not found or not on WhatsApp",
      )
      return
    }

    val editText = roots.firstNotNullOfOrNull { findTopSearchEditText(it) }
    if (editText != null) {
      val typed = editText.text?.toString()?.trim().orEmpty()
      val isPlaceholder =
        typed.isEmpty() ||
          typed.contains("name, number", ignoreCase = true) ||
          typed.equals("search", ignoreCase = true)
      if (isPlaceholder) {
        // Search box got cleared before selecting; re-type the number cleanly
        controller.updateStep(
          AutomationStep.TYPE_MEMBER_NUMBER,
          "Re-entering #${entry.orderIndex}: ${entry.normalizedNumber}",
        )
        return
      }
    }

    val searchBounds = Rect().also { editText?.getBoundsInScreen(it) }
    val minTopY = if (editText != null) searchBounds.bottom else 240

    val contactMatch =
      roots.firstNotNullOfOrNull { r -> findFirstContactResultRowAndCircle(r, minTopY) }
    if (contactMatch != null) {
      if (contactMatch.alreadyAdded) {
        controller.recordCurrentNumberResult(OperationStatus.SKIPPED, "Already in group")
        return
      }
      if (clickNodeOrCenter(contactMatch.circleOrRow)) {
        delay(minOf(stepDelay, 280L))
        controller.recordCurrentNumberResult(
          OperationStatus.SELECTED,
          "Selected in Add Members picker",
        )
        return
      }
    }

    if (stepAttempts >= 7) {
      controller.recordCurrentNumberResult(
        OperationStatus.NOT_FOUND,
        "No selectable contact matched in WhatsApp",
      )
    }
  }

  private suspend fun handleClickConfirmAdd(
    roots: List<AccessibilityNodeInfo>,
    stepDelay: Long,
  ) {
    // 1. Check AlertDialog confirm button ("Add" / "OK" / "Yes")
    val dialogConfirm = roots.firstNotNullOfOrNull { findDialogConfirmButton(it) }

    // 2. Check the full-width green "Add members" pill button (sits above keyboard or at bottom)
    val greenAddMembersButton =
      roots.firstNotNullOfOrNull { findGreenAddMembersPillButton(it) }

    // 3. Fallback FAB in bottom-right corner
    val fab =
      roots.firstNotNullOfOrNull { r ->
        findNodeByViewIdSuffix(r, "next_btn")
          ?: findNodeByViewIdSuffix(r, "fab")
          ?: findNodeByViewIdSuffix(r, "done")
          ?: findConfirmFabInBottomRight(r)
      }

    val target = dialogConfirm ?: greenAddMembersButton ?: fab
    if (target != null && clickNodeOrCenter(target)) {
      delay(maxOf(stepDelay, 700L))
      // Check post-click confirmation dialog ("Add ... to group?" -> Add / OK)
      val postRoots = collectWhatsAppRoots()
      val alertBtn = postRoots.firstNotNullOfOrNull { findDialogConfirmButton(it) }
      if (alertBtn != null) {
        clickNodeOrCenter(alertBtn)
        delay(maxOf(stepDelay, 450L))
      }
      controller.finishBatchConfirmed()
    } else if (stepAttempts > 12) {
      controller.stopWithError("Could not locate green Add members button. Tap it manually in WhatsApp.")
    }
  }

  // --- Accessibility Node Helpers ---

  private data class ContactMatchResult(
    val circleOrRow: AccessibilityNodeInfo,
    val alreadyAdded: Boolean,
  )

  private fun collectAllNodes(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
    val result = mutableListOf<AccessibilityNodeInfo>()
    val visited = HashSet<Int>(128)
    val stack = ArrayDeque<AccessibilityNodeInfo>()
    stack.add(root)
    val maxNodes = 700
    while (stack.isNotEmpty() && result.size < maxNodes) {
      val n = stack.removeFirst()
      val id = System.identityHashCode(n)
      if (!visited.add(id)) continue
      result.add(n)
      val count = runCatching { n.childCount }.getOrDefault(0).coerceAtMost(80)
      for (i in 0 until count) {
        runCatching { n.getChild(i) }.getOrNull()?.let { stack.addLast(it) }
      }
    }
    return result
  }

  private fun findTopSearchEditText(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
    return collectAllNodes(root)
      .filter { it.className?.toString() == "android.widget.EditText" && it.isVisibleToUser }
      .minByOrNull {
        val r = Rect()
        it.getBoundsInScreen(r)
        r.top
      }
  }

  private fun findNodeByViewIdSuffix(
    root: AccessibilityNodeInfo,
    suffix: String,
  ): AccessibilityNodeInfo? {
    return collectAllNodes(root).firstOrNull { node ->
      if (!node.isVisibleToUser) return@firstOrNull false
      val id = node.viewIdResourceName ?: return@firstOrNull false
      id.endsWith(":id/$suffix") || id.endsWith("/$suffix")
    }
  }

  private fun findNodeByContentDescOrTextContains(
    root: AccessibilityNodeInfo,
    candidates: List<String>,
    maxBottomPx: Int = Int.MAX_VALUE,
  ): AccessibilityNodeInfo? {
    val nodes = collectAllNodes(root)
    for (target in candidates) {
      nodes.firstOrNull { node ->
        if (!node.isVisibleToUser) return@firstOrNull false
        val r = Rect()
        node.getBoundsInScreen(r)
        if (r.top > maxBottomPx) return@firstOrNull false
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val txt = node.text?.toString()?.trim().orEmpty()
        desc.equals(target, ignoreCase = true) || txt.equals(target, ignoreCase = true)
      }?.let { return it }

      nodes.firstOrNull { node ->
        if (!node.isVisibleToUser) return@firstOrNull false
        val r = Rect()
        node.getBoundsInScreen(r)
        if (r.top > maxBottomPx) return@firstOrNull false
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val txt = node.text?.toString()?.trim().orEmpty()
        desc.contains(target, ignoreCase = true) || txt.contains(target, ignoreCase = true)
      }?.let { return it }
    }
    return null
  }

  private fun findNodeByTextExact(
    root: AccessibilityNodeInfo,
    candidates: List<String>,
  ): AccessibilityNodeInfo? {
    val nodes = collectAllNodes(root)
    for (target in candidates) {
      nodes.firstOrNull { node ->
        node.isVisibleToUser &&
          node.text?.toString()?.trim()?.equals(target, ignoreCase = true) == true
      }?.let { return it }
    }
    return null
  }

  private fun findGroupSearchResultRow(
    root: AccessibilityNodeInfo,
    editText: AccessibilityNodeInfo?,
    groupTitle: String,
  ): AccessibilityNodeInfo? {
    val editBounds = Rect().also { editText?.getBoundsInScreen(it) }
    val minTopY = if (editText != null) editBounds.bottom + 4 else 140
    val allNodes = collectAllNodes(root)

    val viewIdMatches =
      allNodes.filter { node ->
        if (!node.isVisibleToUser) return@filter false
        if (node == editText || node.className?.toString() == "android.widget.EditText") return@filter false
        val id = node.viewIdResourceName?.lowercase().orEmpty()
        val isChatTitleId =
          id.endsWith(":id/conversations_row_contact_name") ||
            id.endsWith(":id/contact_name") ||
            id.endsWith(":id/chat_name") ||
            id.endsWith(":id/row_title")
        if (!isChatTitleId) return@filter false
        val r = Rect()
        node.getBoundsInScreen(r)
        r.top >= minTopY &&
          node.text?.toString()?.trim()?.contains(groupTitle, ignoreCase = true) == true
      }
    viewIdMatches
      .firstOrNull { it.text?.toString()?.trim()?.equals(groupTitle, ignoreCase = true) == true }
      ?.let { return it }
    viewIdMatches.firstOrNull()?.let { return it }

    val verticalLists = findVerticalListContainers(root, minTopY)
    for (list in verticalLists) {
      var containsFallback: AccessibilityNodeInfo? = null
      for (i in 0 until list.childCount) {
        val row = list.getChild(i) ?: continue
        if (!row.isVisibleToUser) continue
        val rowRect = Rect()
        row.getBoundsInScreen(rowRect)
        if (rowRect.top < minTopY || rowRect.height() < 48) continue

        val rowTexts =
          collectAllNodes(row)
            .mapNotNull { it.text?.toString()?.trim()?.takeIf { t -> t.isNotEmpty() } }
        if (rowTexts.isEmpty()) continue
        val combinedLower = rowTexts.joinToString(" ").lowercase()
        if (
          combinedLower.contains("ask meta ai") ||
            combinedLower.contains("meta ai") ||
            combinedLower.contains("search messages")
        ) {
          continue
        }
        if (rowTexts.any { it.equals(groupTitle, ignoreCase = true) }) {
          return row
        }
        if (
          containsFallback == null &&
            rowTexts.any { it.contains(groupTitle, ignoreCase = true) }
        ) {
          containsFallback = row
        }
      }
      if (containsFallback != null) return containsFallback
    }

    return allNodes
      .filter { node ->
        if (!node.isVisibleToUser) return@filter false
        if (node == editText || node.className?.toString() == "android.widget.EditText") return@filter false
        val txt = node.text?.toString()?.trim().orEmpty()
        if (txt.isEmpty()) return@filter false
        if (txt.contains("meta ai", ignoreCase = true)) return@filter false
        val r = Rect()
        node.getBoundsInScreen(r)
        r.top >= minTopY + 12 &&
          (txt.equals(groupTitle, ignoreCase = true) || txt.contains(groupTitle, ignoreCase = true))
      }
      .sortedByDescending {
        it.text?.toString()?.trim()?.equals(groupTitle, ignoreCase = true) == true
      }
      .firstOrNull()
  }

  private fun isTargetChatToolbarVisible(root: AccessibilityNodeInfo, groupTitle: String): Boolean {
    val titleNode = findNodeByViewIdSuffix(root, "conversation_contact_name") ?: return false
    return titleNode.text?.toString()?.contains(groupTitle, ignoreCase = true) == true
  }

  private fun findTopToolbarTitleNode(
    root: AccessibilityNodeInfo,
    groupTitle: String,
  ): AccessibilityNodeInfo? {
    return collectAllNodes(root).firstOrNull { node ->
      if (!node.isVisibleToUser) return@firstOrNull false
      val txt = node.text?.toString()?.trim().orEmpty()
      val r = Rect()
      node.getBoundsInScreen(r)
      r.top in 40..360 && txt.contains(groupTitle, ignoreCase = true)
    }
  }

  private fun findThreeDotOverflowButton(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
    findNodeByViewIdSuffix(root, "menuitem_overflow")?.let { return it }

    val rootRect = Rect()
    root.getBoundsInScreen(rootRect)
    val screenWidth = rootRect.width().coerceAtLeast(720)

    collectAllNodes(root).firstOrNull { node ->
      if (!node.isVisibleToUser) return@firstOrNull false
      val desc = node.contentDescription?.toString()?.trim().orEmpty()
      val r = Rect()
      node.getBoundsInScreen(r)
      r.top < 420 &&
        r.right > screenWidth * 0.72f &&
        (desc.equals("More options", ignoreCase = true) ||
          desc.equals("More", ignoreCase = true) ||
          desc.contains("more options", ignoreCase = true))
    }?.let { return it }

    return collectAllNodes(root)
      .filter { node ->
        if (!node.isVisibleToUser || !node.isClickable) return@filter false
        val cls = node.className?.toString().orEmpty()
        val r = Rect()
        node.getBoundsInScreen(r)
        (cls.contains("ImageView") || cls.contains("ImageButton") || cls.contains("Button")) &&
          r.top in 30..360 &&
          r.bottom < 420 &&
          r.right > screenWidth * 0.82f &&
          r.width() in 36..200 &&
          r.height() in 36..200
      }
      .maxByOrNull {
        val r = Rect()
        it.getBoundsInScreen(r)
        r.right
      }
  }

  private fun findMenuOrButtonAddMembers(roots: List<AccessibilityNodeInfo>): AccessibilityNodeInfo? {
    for (root in roots) {
      val nodes = collectAllNodes(root)
      val exact =
        nodes.firstOrNull { node ->
          if (!node.isVisibleToUser) return@firstOrNull false
          val txt = node.text?.toString()?.replace('\u00A0', ' ')?.trim()?.lowercase().orEmpty()
          val desc = node.contentDescription?.toString()?.replace('\u00A0', ' ')?.trim()?.lowercase().orEmpty()
          txt == "add members" ||
            txt == "add participants" ||
            desc == "add members" ||
            desc == "add participants"
        }
      if (exact != null) return exact

      val prefix =
        nodes.firstOrNull { node ->
          if (!node.isVisibleToUser) return@firstOrNull false
          val txt = node.text?.toString()?.replace('\u00A0', ' ')?.trim()?.lowercase().orEmpty()
          val desc = node.contentDescription?.toString()?.replace('\u00A0', ' ')?.trim()?.lowercase().orEmpty()
          txt.startsWith("add members") ||
            txt.startsWith("add participants") ||
            desc.startsWith("add members")
        }
      if (prefix != null) return prefix
    }
    return null
  }

  private fun isOnAddMembersPickerScreen(root: AccessibilityNodeInfo): Boolean {
    val nodes = collectAllNodes(root)
    val hasPickerTitleOrBar =
      nodes.any { node ->
        if (!node.isVisibleToUser) return@any false
        val txt = node.text?.toString()?.trim()?.lowercase().orEmpty()
        val r = Rect()
        node.getBoundsInScreen(r)
        (r.top < 420 && (txt == "add members" || txt == "add participants")) ||
          txt.contains("name, number, @username")
      }
    val hasGreenAddButton = findGreenAddMembersPillButton(root) != null
    val hasSearchControl =
      findNodeByViewIdSuffix(root, "menuitem_search") != null || findTopSearchEditText(root) != null
    val hasContactsList = findVerticalListContainers(root, 180).isNotEmpty()
    return (hasPickerTitleOrBar || hasGreenAddButton) && (hasSearchControl || hasContactsList)
  }

  /**
   * Matches the full-width green "Add members" button in modern WhatsApp's Add members picker
   * (sits around mid-screen above the keyboard when open, or near bottom when keyboard is hidden).
   */
  private fun findGreenAddMembersPillButton(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
    val rootRect = Rect()
    root.getBoundsInScreen(rootRect)
    val minTopY = (rootRect.height() * 0.28f).toInt().coerceAtLeast(380)

    return collectAllNodes(root)
      .filter { node ->
        if (!node.isVisibleToUser) return@filter false
        val r = Rect()
        node.getBoundsInScreen(r)
        if (r.top < minTopY || r.height() < 36) return@filter false
        val txt = node.text?.toString()?.trim()?.lowercase().orEmpty()
        val desc = node.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
        val id = node.viewIdResourceName?.lowercase().orEmpty()
        val labelMatches =
          txt == "add members" ||
            txt == "add participants" ||
            txt == "add" ||
            desc == "add members" ||
            desc == "add participants" ||
            id.endsWith(":id/add_members_button") ||
            id.endsWith(":id/confirm_button")
        labelMatches && (node.isClickable || hasClickableParent(node))
      }
      .maxByOrNull {
        val r = Rect()
        it.getBoundsInScreen(r)
        r.bottom
      }
  }

  private fun hasClickableParent(node: AccessibilityNodeInfo): Boolean {
    var p = node.parent
    var depth = 0
    while (p != null && depth < 4) {
      if (p.isClickable && p.isEnabled) return true
      p = p.parent
      depth++
    }
    return false
  }

  private fun findVerticalScrollableContainer(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
    val rootRect = Rect()
    root.getBoundsInScreen(rootRect)
    return collectAllNodes(root).firstOrNull { node ->
      if (!node.isScrollable || !node.isVisibleToUser) return@firstOrNull false
      val r = Rect()
      node.getBoundsInScreen(r)
      r.height() > rootRect.height() * 0.3f
    }
  }

  private fun findVerticalListContainers(
    root: AccessibilityNodeInfo,
    minTopY: Int,
  ): List<AccessibilityNodeInfo> {
    val rootRect = Rect()
    root.getBoundsInScreen(rootRect)
    return collectAllNodes(root).filter { node ->
      if (!node.isVisibleToUser) return@filter false
      val cls = node.className?.toString().orEmpty()
      if (!cls.contains("RecyclerView") && !cls.contains("ListView")) return@filter false
      val r = Rect()
      node.getBoundsInScreen(r)
      if (r.height() < (rootRect.height() * 0.18f).toInt().coerceAtLeast(180)) return@filter false
      if (r.bottom < minTopY + 60) return@filter false
      if (node.childCount >= 2) {
        val c0 = Rect()
        val c1 = Rect()
        node.getChild(0)?.getBoundsInScreen(c0)
        node.getChild(1)?.getBoundsInScreen(c1)
        c1.top >= c0.bottom - 12 || c1.top > c0.top + 20
      } else {
        true
      }
    }
  }

  private fun findFirstContactResultRowAndCircle(
    root: AccessibilityNodeInfo,
    minTopY: Int,
  ): ContactMatchResult? {
    val lists = findVerticalListContainers(root, minTopY)
    for (listContainer in lists) {
      for (i in 0 until listContainer.childCount) {
        val row = listContainer.getChild(i) ?: continue
        if (!row.isVisibleToUser) continue
        val r = Rect()
        row.getBoundsInScreen(r)
        if (r.top < minTopY - 8 || r.height() < 56) continue

        val rowNodes = collectAllNodes(row)
        val rowTexts =
          rowNodes
            .mapNotNull { it.text?.toString()?.trim()?.takeIf { t -> t.isNotEmpty() } }
        if (rowTexts.isEmpty()) continue

        val combinedLower = rowTexts.joinToString(" ").lowercase()
        if (
          combinedLower.contains("invite to whatsapp") ||
            combinedLower.contains("invite via link") ||
            combinedLower.contains("qr code") ||
            combinedLower.contains("new contact") ||
            combinedLower == "contacts on whatsapp" ||
            combinedLower == "frequently contacted"
        ) {
          continue
        }

        val alreadyInGroup =
          !row.isEnabled ||
            combinedLower.contains("already added") ||
            combinedLower.contains("already in")

        val circleNode =
          rowNodes.firstOrNull { n ->
            if (!n.isVisibleToUser) return@firstOrNull false
            val cls = n.className?.toString().orEmpty()
            val id = n.viewIdResourceName?.lowercase().orEmpty()
            (cls.contains("CheckBox") ||
              cls.contains("RadioButton") ||
              id.contains("selection_check") ||
              id.contains("check_box") ||
              id.contains("checkbox"))
          }

        val target =
          if (circleNode != null && circleNode.isClickable && circleNode.isEnabled) circleNode
          else row
        return ContactMatchResult(circleOrRow = target, alreadyAdded = alreadyInGroup)
      }
    }
    return null
  }

  private fun findDialogConfirmButton(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
    return collectAllNodes(root).firstOrNull { node ->
      if (!node.isVisibleToUser || !node.isClickable) return@firstOrNull false
      val cls = node.className?.toString().orEmpty()
      if (!cls.contains("Button")) return@firstOrNull false
      val txt = node.text?.toString()?.trim()?.lowercase().orEmpty()
      txt == "add" || txt == "ok" || txt == "yes"
    }
  }

  private fun findConfirmFabInBottomRight(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
    val rootRect = Rect()
    root.getBoundsInScreen(rootRect)
    return collectAllNodes(root).firstOrNull { node ->
      val cls = node.className?.toString().orEmpty()
      val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
      val txt = node.text?.toString()?.lowercase().orEmpty()
      val r = Rect()
      node.getBoundsInScreen(r)
      node.isVisibleToUser &&
        node.isClickable &&
        (cls.contains("ImageButton") ||
          cls.contains("FloatingActionButton") ||
          desc.contains("add") ||
          desc.contains("done") ||
          desc.contains("next") ||
          txt == "add") &&
        r.bottom > (rootRect.bottom * 0.70f) &&
        r.right > (rootRect.right * 0.62f)
    }
  }

  private suspend fun clearAndSetText(editText: AccessibilityNodeInfo, text: String) {
    editText.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    editText.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
    val existing = editText.text?.toString()?.trim().orEmpty()
    if (
      existing.isNotEmpty() &&
        !existing.contains("search", ignoreCase = true) &&
        !existing.contains("name, number", ignoreCase = true)
    ) {
      val clearArgs =
        Bundle().apply {
          putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "")
        }
      editText.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, clearArgs)
      delay(80)
    }
    val args =
      Bundle().apply {
        putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
      }
    editText.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
  }

  private fun focusAndSetText(editText: AccessibilityNodeInfo, text: String) {
    editText.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    editText.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
    val args =
      Bundle().apply {
        putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
      }
    editText.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
  }

  private fun tapCenterGesture(node: AccessibilityNodeInfo): Boolean {
    return runCatching {
      val rect = Rect()
      node.getBoundsInScreen(rect)
      if (rect.width() <= 0 || rect.height() <= 0) return false
      val cx = rect.exactCenterX().coerceAtLeast(1f)
      val cy = rect.exactCenterY().coerceAtLeast(1f)
      val path = Path().apply { moveTo(cx, cy) }
      val gesture =
        GestureDescription.Builder()
          .addStroke(GestureDescription.StrokeDescription(path, 0L, 75L))
          .build()
      dispatchGesture(gesture, null, null)
    }.getOrDefault(false)
  }

  private fun clickNodeOrCenter(node: AccessibilityNodeInfo): Boolean {
    var cur: AccessibilityNodeInfo? = node
    var depth = 0
    while (cur != null && depth < 5) {
      val cls = cur.className?.toString().orEmpty()
      if (
        cls.contains("ListView") ||
          cls.contains("RecyclerView") ||
          cls.contains("AdapterView") ||
          cls.contains("ScrollView")
      ) {
        break
      }
      if (cur.isClickable && cur.isEnabled) {
        if (runCatching { cur.performAction(AccessibilityNodeInfo.ACTION_CLICK) }.getOrDefault(false)) {
          return true
        }
      }
      cur = runCatching { cur.parent }.getOrNull()
      depth++
    }
    return tapCenterGesture(node)
  }

  companion object {
    @Volatile var instance: WhatsAppAccessibilityService? = null
  }
}
