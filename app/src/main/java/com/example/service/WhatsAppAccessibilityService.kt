package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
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

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
  private var driverJob: Job? = null
  private var stepAttempts = 0
  private var lastStep: AutomationStep = AutomationStep.IDLE
  private var triedGroupInfoFallback = false

  private val controller: AutomationController
    get() = (application as GroupFlowApplication).automationController

  override fun onServiceConnected() {
    super.onServiceConnected()
    instance = this
    if (controller.state.value.isRunning) {
      ensureDriverRunning()
    }
  }

  override fun onAccessibilityEvent(event: AccessibilityEvent?) {
    val pkg = event?.packageName?.toString() ?: rootInActiveWindow?.packageName?.toString()
    if (!isWhatsAppPackage(pkg)) {
      return
    }
    if (controller.state.value.isRunning) {
      ensureDriverRunning()
    }
  }

  fun nudge() {
    if (controller.state.value.isRunning) {
      ensureDriverRunning()
    }
  }

  fun isWhatsAppCurrentlyVisible(): Boolean {
    val pkg = rootInActiveWindow?.packageName?.toString()
    return isWhatsAppPackage(pkg)
  }

  private fun isWhatsAppPackage(pkg: String?): Boolean {
    return pkg == WhatsAppDetector.PACKAGE_WHATSAPP ||
      pkg == WhatsAppDetector.PACKAGE_WHATSAPP_BUSINESS
  }

  private fun ensureDriverRunning() {
    if (driverJob?.isActive == true) return
    driverJob =
      serviceScope.launch {
        try {
          delay(220)
          while (controller.state.value.isRunning) {
            val stepDelay = controller.stepDelayMs.value.coerceIn(150L, 5000L)
            val root = rootInActiveWindow
            if (root != null && isWhatsAppPackage(root.packageName?.toString())) {
              processCurrentStep(root, stepDelay)
            }
            delay(stepDelay)
          }
        } catch (_: Exception) {
          // Guard against transient window/node detachments while WhatsApp animates
        } finally {
          driverJob = null
        }
      }
  }

  override fun onInterrupt() {
    controller.stopAutomation(byUser = false)
  }

  override fun onDestroy() {
    instance = null
    driverJob?.cancel()
    serviceScope.cancel()
    super.onDestroy()
  }

  private suspend fun processCurrentStep(root: AccessibilityNodeInfo, stepDelay: Long) {
    val state = controller.state.value
    if (!state.isRunning) return

    if (state.step != lastStep) {
      lastStep = state.step
      stepAttempts = 0
      if (state.step == AutomationStep.CLICK_HOME_SEARCH || state.step == AutomationStep.CLICK_THREE_DOT_MENU) {
        triedGroupInfoFallback = false
      }
    } else {
      stepAttempts++
    }

    when (state.step) {
      AutomationStep.LAUNCHING_WHATSAPP,
      AutomationStep.CLICK_HOME_SEARCH -> handleClickHomeSearch(root, state.targetGroupTitle)
      AutomationStep.TYPE_GROUP_NAME -> handleTypeGroupName(root, state.targetGroupTitle, stepDelay)
      AutomationStep.OPEN_GROUP_CHAT -> handleOpenGroupChat(root, state.targetGroupTitle, stepDelay)
      AutomationStep.CLICK_THREE_DOT_MENU -> handleClickThreeDotMenu(root, state.targetGroupTitle)
      AutomationStep.CLICK_ADD_MEMBERS -> handleClickAddMembers(root)
      AutomationStep.OPEN_MEMBER_SEARCH -> handleOpenMemberSearch(root)
      AutomationStep.TYPE_MEMBER_NUMBER -> handleTypeMemberNumber(root, stepDelay)
      AutomationStep.SELECT_MEMBER_CIRCLE -> handleSelectMemberCircle(root, stepDelay)
      AutomationStep.CLICK_CONFIRM_ADD -> handleClickConfirmAdd(root, stepDelay)
      else -> Unit
    }
  }

  private fun syncIfAlreadyInsideTargetFlow(
    root: AccessibilityNodeInfo,
    groupTitle: String,
  ): Boolean {
    if (isOnAddMembersPickerScreen(root)) {
      if (findTopSearchEditText(root) != null) {
        val entry = controller.state.value.currentEntry
        if (entry != null) {
          controller.updateStep(
            AutomationStep.TYPE_MEMBER_NUMBER,
            "Entering #${entry.orderIndex}: ${entry.normalizedNumber}",
          )
        } else {
          controller.updateStep(AutomationStep.CLICK_CONFIRM_ADD, "Tapping green Add button...")
        }
      } else {
        controller.updateStep(AutomationStep.OPEN_MEMBER_SEARCH, "Opening member search...")
      }
      return true
    }

    if (findMenuOrButtonAddMembers(root) != null) {
      controller.updateStep(AutomationStep.CLICK_ADD_MEMBERS, "Tapping Add Members...")
      return true
    }

    if (isTargetChatToolbarVisible(root, groupTitle)) {
      controller.updateStep(
        AutomationStep.CLICK_THREE_DOT_MENU,
        "Inside \"$groupTitle\" · Tapping 3 dots (⋮)...",
      )
      return true
    }
    return false
  }

  private fun handleClickHomeSearch(root: AccessibilityNodeInfo, groupTitle: String) {
    if (syncIfAlreadyInsideTargetFlow(root, groupTitle)) return

    val existingEdit = findTopSearchEditText(root)
    if (existingEdit != null) {
      controller.updateStep(AutomationStep.TYPE_GROUP_NAME, "Typing \"$groupTitle\"...")
      return
    }

    val searchNode =
      findNodeByViewIdSuffix(root, "menuitem_search")
        ?: findNodeByViewIdSuffix(root, "search_bar")
        ?: findNodeByViewIdSuffix(root, "my_search_bar")
        ?: findNodeByViewIdSuffix(root, "search_holder")
        ?: findNodeByContentDescOrTextContains(
          root,
          listOf("Ask Meta AI or Search", "Search"),
          maxBottomPx = 480,
        )

    if (searchNode != null && clickNodeOrCenter(searchNode)) {
      controller.updateStep(AutomationStep.TYPE_GROUP_NAME, "Typing \"$groupTitle\"...")
    } else if (stepAttempts > 14) {
      controller.stopWithError("Could not find WhatsApp Search bar. Open WhatsApp Home & Resume.")
    }
  }

  private suspend fun handleTypeGroupName(
    root: AccessibilityNodeInfo,
    groupTitle: String,
    stepDelay: Long,
  ) {
    if (syncIfAlreadyInsideTargetFlow(root, groupTitle)) return

    val editText = findTopSearchEditText(root)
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
    root: AccessibilityNodeInfo,
    groupTitle: String,
    stepDelay: Long,
  ) {
    if (syncIfAlreadyInsideTargetFlow(root, groupTitle)) return

    val editText = findTopSearchEditText(root)
    if (editText != null) {
      val typed = editText.text?.toString()?.trim().orEmpty()
      // Only re-type if the box became empty or holds placeholder text after initial type
      val looksLikePlaceholder =
        typed.isEmpty() ||
          typed.equals("Search", ignoreCase = true) ||
          typed.contains("ask meta ai", ignoreCase = true)
      if (looksLikePlaceholder && stepAttempts >= 2) {
        controller.updateStep(AutomationStep.TYPE_GROUP_NAME, "Re-typing \"$groupTitle\"...")
        return
      }
    }

    val targetRow = findGroupSearchResultRow(root, editText, groupTitle)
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

  private suspend fun handleClickThreeDotMenu(
    root: AccessibilityNodeInfo,
    groupTitle: String,
  ) {
    if (isOnAddMembersPickerScreen(root)) {
      controller.updateStep(AutomationStep.OPEN_MEMBER_SEARCH, "Opening member search...")
      return
    }
    if (findMenuOrButtonAddMembers(root) != null) {
      controller.updateStep(AutomationStep.CLICK_ADD_MEMBERS, "Tapping Add Members...")
      return
    }

    // Verify we actually opened the right group chat if toolbar title is visible
    val titleNode =
      findNodeByViewIdSuffix(root, "conversation_contact_name")
        ?: findTopToolbarTitleNode(root, groupTitle)
    if (titleNode != null) {
      val visibleTitle = titleNode.text?.toString()?.trim().orEmpty()
      if (visibleTitle.isNotEmpty() && !visibleTitle.contains(groupTitle, ignoreCase = true)) {
        controller.stopWithError("Wrong chat opened (\"$visibleTitle\" != \"$groupTitle\"). Stopped safely.")
        return
      }
    }

    val overflowBtn = findThreeDotOverflowButton(root)
    if (overflowBtn != null && clickNodeOrCenter(overflowBtn)) {
      controller.updateStep(AutomationStep.CLICK_ADD_MEMBERS, "Tapping Add Members in menu...")
      return
    }

    if (stepAttempts > 10) {
      controller.stopWithError("Could not find top-right 3-dot (⋮) button inside \"$groupTitle\".")
    }
  }

  private suspend fun handleClickAddMembers(root: AccessibilityNodeInfo) {
    if (isOnAddMembersPickerScreen(root)) {
      controller.updateStep(AutomationStep.OPEN_MEMBER_SEARCH, "Opening member search...")
      return
    }

    val addMembersNode = findMenuOrButtonAddMembers(root)
    if (addMembersNode != null && clickNodeOrCenter(addMembersNode)) {
      controller.updateStep(AutomationStep.OPEN_MEMBER_SEARCH, "Opening member search...")
      return
    }

    // Fallback for WhatsApp variants where "Add members" is inside "Group info" instead of 3-dot menu
    if (!triedGroupInfoFallback && stepAttempts >= 3) {
      val groupInfoMenuItem =
        findNodeByTextExact(root, listOf("Group info", "Group settings"))
      if (groupInfoMenuItem != null && clickNodeOrCenter(groupInfoMenuItem)) {
        triedGroupInfoFallback = true
        return
      }
    }

    if (triedGroupInfoFallback) {
      val scrollable = findVerticalScrollableContainer(root)
      if (scrollable != null && stepAttempts < 8) {
        scrollable.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
        return
      }
    }

    if (stepAttempts >= 10) {
      controller.stopWithError("Add Members option not found. Verify you are an admin of this group.")
    }
  }

  private fun handleOpenMemberSearch(root: AccessibilityNodeInfo) {
    val existingEdit = findTopSearchEditText(root)
    if (existingEdit != null) {
      val entry = controller.state.value.currentEntry
      if (entry == null) {
        controller.updateStep(AutomationStep.CLICK_CONFIRM_ADD, "Tapping green Add button...")
      } else {
        controller.updateStep(
          AutomationStep.TYPE_MEMBER_NUMBER,
          "Entering #${entry.orderIndex}: ${entry.normalizedNumber}",
        )
      }
      return
    }

    val searchBtn =
      findNodeByViewIdSuffix(root, "menuitem_search")
        ?: findNodeByContentDescOrTextContains(root, listOf("Search"), maxBottomPx = 420)
    if (searchBtn != null && clickNodeOrCenter(searchBtn)) {
      val entry = controller.state.value.currentEntry
      controller.updateStep(
        AutomationStep.TYPE_MEMBER_NUMBER,
        "Entering #${entry?.orderIndex ?: 1}: ${entry?.normalizedNumber.orEmpty()}",
      )
    } else if (stepAttempts > 10) {
      controller.stopWithError("Could not open search bar inside Add Members screen.")
    }
  }

  private suspend fun handleTypeMemberNumber(root: AccessibilityNodeInfo, stepDelay: Long) {
    val entry = controller.state.value.currentEntry
    if (entry == null) {
      controller.updateStep(AutomationStep.CLICK_CONFIRM_ADD, "All numbers processed. Confirming...")
      return
    }

    val editText = findTopSearchEditText(root)
    if (editText == null) {
      controller.updateStep(AutomationStep.OPEN_MEMBER_SEARCH, "Opening member search...")
      return
    }

    val currentText = editText.text?.toString()?.trim().orEmpty()
    if (!currentText.equals(entry.normalizedNumber, ignoreCase = true)) {
      clearAndSetText(editText, entry.normalizedNumber)
      delay(maxOf(stepDelay, 380L))
    }

    controller.updateStep(
      AutomationStep.SELECT_MEMBER_CIRCLE,
      "Selecting #${entry.orderIndex}: ${entry.normalizedNumber}",
    )
  }

  private suspend fun handleSelectMemberCircle(root: AccessibilityNodeInfo, stepDelay: Long) {
    val entry = controller.state.value.currentEntry
    if (entry == null) {
      controller.updateStep(AutomationStep.CLICK_CONFIRM_ADD, "Tapping green Add button...")
      return
    }

    val allNodes = collectAllNodes(root)
    val notFound =
      allNodes.any { node ->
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

    val editText = findTopSearchEditText(root)
    val searchBounds = Rect().also { editText?.getBoundsInScreen(it) }
    val minTopY = if (editText != null) searchBounds.bottom else 240

    val contactMatch = findFirstContactResultRowAndCircle(root, minTopY)
    if (contactMatch != null) {
      if (contactMatch.alreadyAdded) {
        controller.recordCurrentNumberResult(
          OperationStatus.SKIPPED,
          "Already in group",
        )
        return
      }
      val clickedTarget = contactMatch.circleOrRow
      if (clickNodeOrCenter(clickedTarget)) {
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

  private suspend fun handleClickConfirmAdd(root: AccessibilityNodeInfo, stepDelay: Long) {
    val dialogConfirm =
      findDialogConfirmButton(root)

    val fab =
      findNodeByViewIdSuffix(root, "next_btn")
        ?: findNodeByViewIdSuffix(root, "fab")
        ?: findNodeByViewIdSuffix(root, "done")
        ?: findConfirmFabInBottomRight(root)

    val target = dialogConfirm ?: fab
    if (target != null && clickNodeOrCenter(target)) {
      delay(maxOf(stepDelay, 650L))
      // Check if clicking the green FAB opened a confirmation alert ("Add ... to group?" -> Add / OK)
      val postDialogRoot = rootInActiveWindow
      if (postDialogRoot != null) {
        val alertBtn = findDialogConfirmButton(postDialogRoot)
        if (alertBtn != null) {
          clickNodeOrCenter(alertBtn)
          delay(maxOf(stepDelay, 450L))
        }
      }
      controller.finishBatchConfirmed()
    } else if (stepAttempts > 10) {
      controller.stopWithError("Could not locate green Add button. Tap it manually in WhatsApp.")
    }
  }

  // --- Accessibility Node Helpers ---

  private data class ContactMatchResult(
    val circleOrRow: AccessibilityNodeInfo,
    val alreadyAdded: Boolean,
  )

  private fun collectAllNodes(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
    val result = mutableListOf<AccessibilityNodeInfo>()
    val stack = ArrayDeque<AccessibilityNodeInfo>()
    stack.add(root)
    while (stack.isNotEmpty()) {
      val n = stack.removeFirst()
      result.add(n)
      for (i in 0 until n.childCount) {
        n.getChild(i)?.let { stack.addLast(it) }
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
      // Exact first
      nodes.firstOrNull { node ->
        if (!node.isVisibleToUser) return@firstOrNull false
        val r = Rect()
        node.getBoundsInScreen(r)
        if (r.top > maxBottomPx) return@firstOrNull false
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val txt = node.text?.toString()?.trim().orEmpty()
        desc.equals(target, ignoreCase = true) || txt.equals(target, ignoreCase = true)
      }?.let { return it }

      // Contains fallback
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

    // 1. Prefer known WhatsApp chat-row title view IDs below the search bar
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

    // 2. Look inside vertical list containers below search bar, skipping Meta AI / prompt chips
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

    // 3. General fallback below search bar (ignoring Meta AI & EditText)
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

    // Look for "More options" / "More" in top toolbar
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

    // Fallback: rightmost clickable icon button in top toolbar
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

  private fun findMenuOrButtonAddMembers(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
    return collectAllNodes(root).firstOrNull { node ->
      if (!node.isVisibleToUser) return@firstOrNull false
      val txt = node.text?.toString()?.trim()?.lowercase().orEmpty()
      val desc = node.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
      txt == "add members" ||
        txt == "add participants" ||
        desc == "add members" ||
        desc == "add participants"
    }
  }

  private fun isOnAddMembersPickerScreen(root: AccessibilityNodeInfo): Boolean {
    val hasPickerTitleOrBar =
      collectAllNodes(root).any { node ->
        if (!node.isVisibleToUser) return@any false
        val txt = node.text?.toString()?.trim()?.lowercase().orEmpty()
        val r = Rect()
        node.getBoundsInScreen(r)
        r.top < 420 && (txt == "add members" || txt == "add participants")
      }
    val hasSearchControl =
      findNodeByViewIdSuffix(root, "menuitem_search") != null || findTopSearchEditText(root) != null
    val hasContactsList = findVerticalListContainers(root, 180).isNotEmpty()
    return hasPickerTitleOrBar && (hasSearchControl || hasContactsList)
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
      // Exclude horizontal selected-contact chip strips (short height at the top)
      if (r.height() < (rootRect.height() * 0.22f).toInt().coerceAtLeast(220)) return@filter false
      if (r.bottom < minTopY + 80) return@filter false
      // Verify vertical stacking if multiple children exist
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

        // Prefer clicking the selection circle / checkbox inside the row if present and clickable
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
    if (existing.isNotEmpty() && !existing.contains("search", ignoreCase = true)) {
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

  private fun clickNodeOrCenter(node: AccessibilityNodeInfo): Boolean {
    var cur: AccessibilityNodeInfo? = node
    while (cur != null) {
      if (cur.isClickable && cur.isEnabled) {
        if (cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
      }
      cur = cur.parent
    }
    val rect = Rect()
    node.getBoundsInScreen(rect)
    if (rect.width() > 0 && rect.height() > 0) {
      val path = Path().apply { moveTo(rect.exactCenterX(), rect.exactCenterY()) }
      val gesture =
        GestureDescription.Builder()
          .addStroke(GestureDescription.StrokeDescription(path, 0L, 60L))
          .build()
      return dispatchGesture(gesture, null, null)
    }
    return false
  }

  companion object {
    @Volatile var instance: WhatsAppAccessibilityService? = null
  }
}
