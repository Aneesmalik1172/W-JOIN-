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
  private var activeWorker: Job? = null
  private var stepAttempts = 0
  private var lastStep: AutomationStep = AutomationStep.IDLE

  private val controller: AutomationController
    get() = (application as GroupFlowApplication).automationController

  override fun onServiceConnected() {
    super.onServiceConnected()
    instance = this
  }

  override fun onAccessibilityEvent(event: AccessibilityEvent?) {
    val pkg = event?.packageName?.toString() ?: rootInActiveWindow?.packageName?.toString()
    if (pkg != WhatsAppDetector.PACKAGE_WHATSAPP && pkg != WhatsAppDetector.PACKAGE_WHATSAPP_BUSINESS) {
      return
    }
    val current = controller.state.value
    if (!current.isRunning) return

    if (activeWorker?.isActive == true) return

    activeWorker =
      serviceScope.launch {
        try {
          delay(450)
          if (!controller.state.value.isRunning) return@launch
          processCurrentStep()
        } catch (_: Exception) {
          // Safe guard against transient node detachments
        }
      }
  }

  override fun onInterrupt() {
    controller.stopAutomation(byUser = false)
  }

  override fun onDestroy() {
    instance = null
    serviceScope.cancel()
    super.onDestroy()
  }

  private suspend fun processCurrentStep() {
    val state = controller.state.value
    if (!state.isRunning) return

    val root = rootInActiveWindow ?: return
    val rootPkg = root.packageName?.toString().orEmpty()
    if (rootPkg != WhatsAppDetector.PACKAGE_WHATSAPP && rootPkg != WhatsAppDetector.PACKAGE_WHATSAPP_BUSINESS) {
      return
    }

    if (state.step != lastStep) {
      lastStep = state.step
      stepAttempts = 0
    } else {
      stepAttempts++
    }

    when (state.step) {
      AutomationStep.LAUNCHING_WHATSAPP,
      AutomationStep.CLICK_HOME_SEARCH -> handleClickHomeSearch(root, state.targetGroupTitle)
      AutomationStep.TYPE_GROUP_NAME -> handleTypeGroupName(root, state.targetGroupTitle)
      AutomationStep.OPEN_GROUP_CHAT -> handleOpenGroupChat(root, state.targetGroupTitle)
      AutomationStep.OPEN_GROUP_INFO -> handleOpenGroupInfo(root, state.targetGroupTitle)
      AutomationStep.CLICK_ADD_MEMBERS -> handleClickAddMembers(root)
      AutomationStep.OPEN_MEMBER_SEARCH -> handleOpenMemberSearch(root)
      AutomationStep.TYPE_MEMBER_NUMBER -> handleTypeMemberNumber(root)
      AutomationStep.SELECT_MEMBER_CIRCLE -> handleSelectMemberCircle(root)
      AutomationStep.CLICK_CONFIRM_ADD -> handleClickConfirmAdd(root)
      else -> Unit
    }
  }

  private suspend fun handleClickHomeSearch(root: AccessibilityNodeInfo, groupTitle: String) {
    // Check if we're already inside the target group chat
    if (isTargetChatToolbarVisible(root, groupTitle)) {
      controller.updateStep(AutomationStep.OPEN_GROUP_INFO, "Inside \"$groupTitle\" · Opening settings...")
      return
    }

    // Check if search EditText is already open
    val existingEdit = findTopSearchEditText(root)
    if (existingEdit != null) {
      controller.updateStep(AutomationStep.TYPE_GROUP_NAME, "Typing \"$groupTitle\"...")
      return
    }

    val searchNode =
      findNodeByViewIdSuffix(root, "menuitem_search")
        ?: findNodeByViewIdSuffix(root, "search_bar")
        ?: findNodeByViewIdSuffix(root, "my_search_bar")
        ?: findNodeByContentDescOrText(root, listOf("Search", "Ask Meta AI or Search"))

    if (searchNode != null && clickNodeOrCenter(searchNode)) {
      controller.updateStep(AutomationStep.TYPE_GROUP_NAME, "Typing \"$groupTitle\"...")
      delay(650)
    } else if (stepAttempts > 12) {
      controller.stopWithError("Could not find WhatsApp Search bar. Open WhatsApp Home & Resume.")
    }
  }

  private suspend fun handleTypeGroupName(root: AccessibilityNodeInfo, groupTitle: String) {
    val editText = findTopSearchEditText(root)
    if (editText != null) {
      focusAndSetText(editText, groupTitle)
      controller.updateStep(AutomationStep.OPEN_GROUP_CHAT, "Searching for \"$groupTitle\"...")
      delay(1100)
    } else if (stepAttempts > 8) {
      controller.updateStep(AutomationStep.CLICK_HOME_SEARCH, "Retrying Search button...")
    }
  }

  private suspend fun handleOpenGroupChat(root: AccessibilityNodeInfo, groupTitle: String) {
    val editText = findTopSearchEditText(root)
    val editBounds = Rect().also { editText?.getBoundsInScreen(it) }

    val allNodes = collectAllNodes(root)
    val candidates =
      allNodes.filter { node ->
        val txt = node.text?.toString()?.trim().orEmpty()
        if (txt.isEmpty()) return@filter false
        if (node.className?.toString() == "android.widget.EditText") return@filter false
        val b = Rect()
        node.getBoundsInScreen(b)
        // Must appear below the search bar
        val belowSearch = editText == null || b.top >= editBounds.bottom - 10
        belowSearch && txt.equals(groupTitle, ignoreCase = true)
      }.ifEmpty {
        allNodes.filter { node ->
          val txt = node.text?.toString()?.trim().orEmpty()
          if (txt.isEmpty() || node.className?.toString() == "android.widget.EditText") return@filter false
          val b = Rect()
          node.getBoundsInScreen(b)
          val belowSearch = editText == null || b.top >= editBounds.bottom - 10
          belowSearch && txt.contains(groupTitle, ignoreCase = true)
        }
      }

    val targetRow = candidates.firstOrNull()
    if (targetRow != null && clickNodeOrCenter(targetRow)) {
      controller.updateStep(AutomationStep.OPEN_GROUP_INFO, "Opening \"$groupTitle\" info...")
      delay(800)
    } else if (stepAttempts > 10) {
      controller.stopWithError("Group \"$groupTitle\" not found in WhatsApp search results.")
    }
  }

  private suspend fun handleOpenGroupInfo(root: AccessibilityNodeInfo, groupTitle: String) {
    // Check if we're already on Group Info (Add members visible)
    if (findAddMembersNode(root) != null) {
      controller.updateStep(AutomationStep.CLICK_ADD_MEMBERS, "Clicking Add Members...")
      return
    }

    val titleNode =
      findNodeByViewIdSuffix(root, "conversation_contact_name")
        ?: findTopToolbarTitleNode(root, groupTitle)

    if (titleNode != null) {
      val visibleTitle = titleNode.text?.toString()?.trim().orEmpty()
      if (visibleTitle.isNotEmpty() && !visibleTitle.contains(groupTitle, ignoreCase = true)) {
        controller.stopWithError("Wrong chat opened (\"$visibleTitle\" != \"$groupTitle\"). Stopped safely.")
        return
      }
      val toolbarNode = findNodeByViewIdSuffix(root, "conversation_toolbar") ?: titleNode
      if (clickNodeOrCenter(toolbarNode)) {
        controller.updateStep(AutomationStep.CLICK_ADD_MEMBERS, "Opening Add Members...")
        delay(850)
        return
      }
    }

    if (stepAttempts > 10) {
      controller.stopWithError("Could not open Group Settings header for \"$groupTitle\".")
    }
  }

  private suspend fun handleClickAddMembers(root: AccessibilityNodeInfo) {
    // If already on Add Members picker screen
    if (isOnAddMembersPickerScreen(root)) {
      controller.updateStep(AutomationStep.OPEN_MEMBER_SEARCH, "Opening member search...")
      return
    }

    val addMembersNode = findAddMembersNode(root)
    if (addMembersNode != null && clickNodeOrCenter(addMembersNode)) {
      controller.updateStep(AutomationStep.OPEN_MEMBER_SEARCH, "Opening member search...")
      delay(900)
      return
    }

    // Try scrolling down Group Info to reveal "Add members"
    val scrollable = findScrollableContainer(root)
    if (scrollable != null && stepAttempts < 5) {
      scrollable.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
      delay(650)
      return
    }

    if (stepAttempts >= 6) {
      controller.stopWithError("Add Members option not found. Verify you are an admin of this group.")
    }
  }

  private suspend fun handleOpenMemberSearch(root: AccessibilityNodeInfo) {
    val existingEdit = findTopSearchEditText(root)
    if (existingEdit != null) {
      val entry = controller.state.value.currentEntry
      controller.updateStep(
        AutomationStep.TYPE_MEMBER_NUMBER,
        "Entering #${entry?.orderIndex ?: 1}: ${entry?.normalizedNumber.orEmpty()}",
      )
      return
    }

    val searchBtn =
      findNodeByViewIdSuffix(root, "menuitem_search")
        ?: findNodeByContentDescOrText(root, listOf("Search"))
    if (searchBtn != null && clickNodeOrCenter(searchBtn)) {
      val entry = controller.state.value.currentEntry
      controller.updateStep(
        AutomationStep.TYPE_MEMBER_NUMBER,
        "Entering #${entry?.orderIndex ?: 1}: ${entry?.normalizedNumber.orEmpty()}",
      )
      delay(650)
    } else if (stepAttempts > 8) {
      controller.stopWithError("Could not open search bar inside Add Members screen.")
    }
  }

  private suspend fun handleTypeMemberNumber(root: AccessibilityNodeInfo) {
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

    focusAndSetText(editText, entry.normalizedNumber)
    controller.updateStep(
      AutomationStep.SELECT_MEMBER_CIRCLE,
      "Selecting #${entry.orderIndex}: ${entry.normalizedNumber}",
    )
    delay(1150)
  }

  private suspend fun handleSelectMemberCircle(root: AccessibilityNodeInfo) {
    val entry = controller.state.value.currentEntry
    if (entry == null) {
      controller.updateStep(AutomationStep.CLICK_CONFIRM_ADD, "Confirming Add Members...")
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
      delay(500)
      return
    }

    val editText = findTopSearchEditText(root)
    val searchBounds = Rect().also { editText?.getBoundsInScreen(it) }

    // Look for contact row or selection circle below the search bar
    val contactRow = findFirstContactResultRow(root, searchBounds.bottom)
    if (contactRow != null && clickNodeOrCenter(contactRow)) {
      val hasMore =
        controller.recordCurrentNumberResult(
          OperationStatus.SELECTED,
          "Selected in Add Members picker",
        )
      delay(600)
      if (!hasMore) {
        // Proceed to click confirm button immediately on next pass
        delay(450)
      }
      return
    }

    if (stepAttempts >= 5) {
      controller.recordCurrentNumberResult(
        OperationStatus.NOT_FOUND,
        "No selectable contact matched in WhatsApp",
      )
      delay(450)
    }
  }

  private suspend fun handleClickConfirmAdd(root: AccessibilityNodeInfo) {
    // Check if confirmation dialog appeared ("Add ... to group?" -> Add / OK)
    val dialogConfirm =
      findNodeByTextExact(root, listOf("Add", "OK"))?.takeIf { node ->
        val b = Rect()
        node.getBoundsInScreen(b)
        // Dialog button typically in center/middle-bottom, clickable Button
        node.className?.toString()?.contains("Button") == true
      }

    val fab =
      findNodeByViewIdSuffix(root, "next_btn")
        ?: findNodeByViewIdSuffix(root, "fab")
        ?: findNodeByViewIdSuffix(root, "done")
        ?: findConfirmFabInBottomRight(root)

    val target = dialogConfirm ?: fab
    if (target != null && clickNodeOrCenter(target)) {
      delay(800)
      // Check once more if clicking FAB popped a confirmation dialog
      val postDialogRoot = rootInActiveWindow
      if (postDialogRoot != null) {
        val alertBtn =
          findNodeByTextExact(postDialogRoot, listOf("Add", "OK"))?.takeIf {
            it.className?.toString()?.contains("Button") == true
          }
        if (alertBtn != null) {
          clickNodeOrCenter(alertBtn)
          delay(600)
        }
      }
      controller.finishBatchConfirmed()
    } else if (stepAttempts > 8) {
      controller.stopWithError("Could not locate final Add/Confirm button. Tap it manually in WhatsApp.")
    }
  }

  // --- Accessibility Node Helpers ---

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
      val id = node.viewIdResourceName ?: return@firstOrNull false
      id.endsWith(":id/$suffix") || id.endsWith("/$suffix")
    }
  }

  private fun findNodeByContentDescOrText(
    root: AccessibilityNodeInfo,
    candidates: List<String>,
  ): AccessibilityNodeInfo? {
    val nodes = collectAllNodes(root)
    for (target in candidates) {
      nodes.firstOrNull { node ->
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val txt = node.text?.toString()?.trim().orEmpty()
        desc.equals(target, ignoreCase = true) || txt.equals(target, ignoreCase = true)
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
        node.text?.toString()?.trim()?.equals(target, ignoreCase = true) == true
      }?.let { return it }
    }
    return null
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
      val txt = node.text?.toString()?.trim().orEmpty()
      val r = Rect()
      node.getBoundsInScreen(r)
      r.top in 40..360 && txt.equals(groupTitle, ignoreCase = true)
    }
  }

  private fun findAddMembersNode(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
    return collectAllNodes(root).firstOrNull { node ->
      val txt = node.text?.toString()?.trim()?.lowercase().orEmpty()
      val desc = node.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
      txt == "add members" ||
        txt == "add participants" ||
        txt == "add" && desc.contains("add") ||
        desc == "add members" ||
        desc == "add participants"
    }
  }

  private fun isOnAddMembersPickerScreen(root: AccessibilityNodeInfo): Boolean {
    return collectAllNodes(root).any { node ->
      val txt = node.text?.toString()?.trim()?.lowercase().orEmpty()
      txt == "add members" || txt == "add participants"
    } && (findNodeByViewIdSuffix(root, "menuitem_search") != null || findTopSearchEditText(root) != null)
  }

  private fun findScrollableContainer(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
    return collectAllNodes(root).firstOrNull { it.isScrollable && it.isVisibleToUser }
  }

  private fun findFirstContactResultRow(
    root: AccessibilityNodeInfo,
    searchBarBottom: Int,
  ): AccessibilityNodeInfo? {
    val nodes = collectAllNodes(root)
    // Prefer an actual CheckBox / RadioButton / selection circle below search bar
    val checkNode =
      nodes.firstOrNull { node ->
        val cls = node.className?.toString().orEmpty()
        val r = Rect()
        node.getBoundsInScreen(r)
        node.isVisibleToUser &&
          r.top >= searchBarBottom &&
          (cls.contains("CheckBox") || cls.contains("RadioButton"))
      }
    if (checkNode != null) return checkNode

    // Otherwise find first clickable contact item inside RecyclerView/ListView below search bar
    val listContainer =
      nodes.firstOrNull {
        val cls = it.className?.toString().orEmpty()
        (cls.contains("RecyclerView") || cls.contains("ListView")) && it.isVisibleToUser
      } ?: return null

    for (i in 0 until listContainer.childCount) {
      val child = listContainer.getChild(i) ?: continue
      val r = Rect()
      child.getBoundsInScreen(r)
      if (!child.isVisibleToUser || r.top < searchBarBottom || r.height() < 40) continue
      val childText = collectAllNodes(child).mapNotNull { it.text?.toString()?.trim() }.joinToString(" ").lowercase()
      if (childText.contains("invite to whatsapp") || childText.contains("search")) continue
      if (child.isClickable) return child
    }
    return null
  }

  private fun findConfirmFabInBottomRight(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
    val rootRect = Rect()
    root.getBoundsInScreen(rootRect)
    return collectAllNodes(root).firstOrNull { node ->
      val cls = node.className?.toString().orEmpty()
      val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
      val r = Rect()
      node.getBoundsInScreen(r)
      node.isVisibleToUser &&
        node.isClickable &&
        (cls.contains("ImageButton") || cls.contains("FloatingActionButton") || desc.contains("add") || desc.contains("done") || desc.contains("next")) &&
        r.bottom > (rootRect.bottom * 0.72f) &&
        r.right > (rootRect.right * 0.65f)
    }
  }

  private fun focusAndSetText(editText: AccessibilityNodeInfo, text: String) {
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
    // Safe bounds tap on exact visible node center when clickable ancestor is absent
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
