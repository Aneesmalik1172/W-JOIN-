package com.example.data.local

enum class OperationStatus(val displayName: String) {
  PENDING("Pending"),
  SELECTED("Selected"),
  ADDED("Added"),
  NOT_FOUND("Not Found"),
  FAILED("Failed"),
  SKIPPED("Skipped");

  val isSuccessful: Boolean
    get() = this == ADDED || this == SELECTED
}

enum class AutomationStep(val label: String) {
  IDLE("Ready to Start"),
  LAUNCHING_WHATSAPP("Opening WhatsApp..."),
  CLICK_HOME_SEARCH("Tapping Search on WhatsApp..."),
  TYPE_GROUP_NAME("Searching Target Group..."),
  OPEN_GROUP_CHAT("Opening Group Chat..."),
  CLICK_THREE_DOT_MENU("Tapping 3-Dot Menu (⋮)..."),
  CLICK_ADD_MEMBERS("Tapping Add Members..."),
  OPEN_MEMBER_SEARCH("Opening Member Search..."),
  TYPE_MEMBER_NUMBER("Entering Number..."),
  SELECT_MEMBER_CIRCLE("Selecting Contact Circle..."),
  CLICK_CONFIRM_ADD("Tapping Green Add Button..."),
  COMPLETED("All Done!"),
  STOPPED("Stopped (Resume Ready)"),
  ERROR("Stopped · Check Message"),
}
