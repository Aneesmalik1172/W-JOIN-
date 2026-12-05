package com.example.data.local

enum class OperationStatus(val displayName: String) {
  PENDING("Pending"),
  CONTACT_NOT_FOUND("Contact Not Found"),
  AWAITING_CONFIRMATION("Awaiting Confirmation"),
  SUCCESSFULLY_ADDED("Successfully Added"),
  INVITATION_REQUIRED("Invitation Required"),
  FAILED("Failed"),
  SKIPPED("Skipped");

  val isSuccessful: Boolean
    get() = this == SUCCESSFULLY_ADDED

  val isFailureBucket: Boolean
    get() = this == CONTACT_NOT_FOUND || this == FAILED || this == INVITATION_REQUIRED
}

enum class SessionState(val displayName: String) {
  IDLE("Idle"),
  RUNNING("Running"),
  PAUSED("Paused"),
  AWAITING_GROUP_CONFIRM("Awaiting Group Confirmation"),
  AWAITING_MEMBER_CONFIRM("Awaiting Member Confirmation"),
  COMPLETED("Completed"),
  INTERRUPTED("Interrupted"),
  STOPPED("Stopped"),
}
