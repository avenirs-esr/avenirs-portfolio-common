package fr.avenirsesr.portfolio.common.error.domain.model.enums;

import java.text.MessageFormat;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum EErrorCode {
  // 404 Not Found
  USER_NOT_FOUND("User not found", HttpStatus.NOT_FOUND),
  EXTERNAL_USER_NOT_FOUND("External user not found", HttpStatus.NOT_FOUND),
  EXTERNAL_USER_REMOVED("External user was removed", HttpStatus.NOT_FOUND),
  EXTERNAL_USER_AFFILIATION_NOT_FOUND("External user affiliation not found", HttpStatus.NOT_FOUND),
  USER_CATEGORY_NOT_FOUND("User category not found", HttpStatus.NOT_FOUND),
  PROGRAM_NOT_FOUND("Program not found", HttpStatus.NOT_FOUND),
  TRAINING_PATH_NOT_FOUND("Training path not found", HttpStatus.NOT_FOUND),
  SKILL_NOT_FOUND("Skill not found", HttpStatus.NOT_FOUND),
  SKILL_REFERENTIAL_NOT_FOUND("Skill referential not found", HttpStatus.NOT_FOUND),
  SKILL_LEVEL_NOT_FOUND("Skill level not found", HttpStatus.NOT_FOUND),
  TRACE_NOT_FOUND("Trace not found", HttpStatus.NOT_FOUND),
  AMS_NOT_FOUND("AMS not found", HttpStatus.NOT_FOUND),
  SKILL_PROGRESS_NOT_FOUND("Skill progress not found", HttpStatus.NOT_FOUND),
  STUDENT_PROGRESS_NOT_FOUND("Student progress not found", HttpStatus.NOT_FOUND),
  FILE_NOT_FOUND("File not found", HttpStatus.NOT_FOUND),
  ATTACHMENT_NOT_FOUND("Attachment not found", HttpStatus.NOT_FOUND),
  ASSOCIATION_NOT_FOUND("Association not found", HttpStatus.NOT_FOUND),
  SELF_KNOWLEDGE_ELEMENT_NOT_FOUND("Self knowledge element not found", HttpStatus.NOT_FOUND),
  SELF_KNOWLEDGE_CATEGORY_NOT_FOUND("Self knowledge category not found", HttpStatus.NOT_FOUND),
  DECLARED_EXPERIENCE_NOT_FOUND("Declared experience", HttpStatus.NOT_FOUND),
  DECLARED_PROGRAM_NOT_FOUND("Declared program not found", HttpStatus.NOT_FOUND),
  INSTITUTION_CONFIG_NOT_FOUND("Institution configuration not found", HttpStatus.NOT_FOUND),
  INSTITUTION_NOT_FOUND("Institution not found", HttpStatus.NOT_FOUND),
  GROUP_NOT_FOUND("Group not found", HttpStatus.NOT_FOUND),
  ACTIVITY_NOT_FOUND("Activity not found", HttpStatus.NOT_FOUND),
  ACTIVITY_DRAFT_NOT_FOUND("Activity draft not found", HttpStatus.NOT_FOUND),
  ACTIVITY_UNPUBLISHED("Activity is unpublished", HttpStatus.CONFLICT),
  DECLARED_ACTIVITY_NOT_FOUND("Declared activity not found", HttpStatus.NOT_FOUND),
  FEEDBACK_NOT_FOUND("Feedback not found", HttpStatus.NOT_FOUND),
  NOTIFICATION_NOT_FOUND("Notification not found", HttpStatus.NOT_FOUND),
  CGU_NOT_FOUND("Terms of use not found", HttpStatus.NOT_FOUND),
  TOOL_NOT_FOUND("Tool not found", HttpStatus.NOT_FOUND),

  // 403 Forbidden
  ACCESS_DENIED("Access denied", HttpStatus.FORBIDDEN),
  USER_NOT_AUTHORIZED("User not authorized", HttpStatus.FORBIDDEN),
  ACTIVITY_AUTHORIZATION_CHANGE_NOT_ALLOWED(
      "This change of activity authorizations is not allowed", HttpStatus.FORBIDDEN),
  USER_IS_NOT_STUDENT_EXCEPTION("User is not student", HttpStatus.FORBIDDEN),
  USER_IS_NOT_STAFF_EXCEPTION("User is not staff", HttpStatus.FORBIDDEN),
  EXTERNAL_USER_BLOCKED("External user was blocked", HttpStatus.FORBIDDEN),
  MAXIMUM_ALLOWED_ASSOCIATIONS_REACHED(
      "The maximum allowed associations is already reached", HttpStatus.FORBIDDEN),
  ACTIVITY_TARGET_NOT_ACCESSIBLE(
      "The targeted institution or group is not part of the staff accessible perimeter",
      HttpStatus.FORBIDDEN),

  // 401 Unauthorized
  UNAUTHENTICATED_SESSION("Unauthenticated session", HttpStatus.UNAUTHORIZED),

  // 409 Conflict
  FEEDBACK_MAXIMUM_ITERATION_REACHED("Maximum feedback iteration reached", HttpStatus.CONFLICT),
  FEEDBACK_IN_PROCESS("A feedback is currently in process", HttpStatus.CONFLICT),
  FEEDBACK_SUBMITTED("This feedback has already been submitted", HttpStatus.CONFLICT),
  FEEDBACK_SEEN("This feedback can no longer be edited once seen", HttpStatus.CONFLICT),
  USER_ALREADY_EXISTS("User already exists", HttpStatus.CONFLICT),
  SKILL_PROGRESS_ALREADY_EXISTS(
      "This skill is already assigned to the student", HttpStatus.CONFLICT),
  DECLARED_ACTIVITY_ALREADY_EXIST("Declared activity already exist", HttpStatus.CONFLICT),
  DECLARED_ACTIVITY_ALREADY_FINISHED("Declared activity already finished", HttpStatus.CONFLICT),
  DECLARED_ACTIVITY_HAS_NOT_STARTED("Declared activity has not started", HttpStatus.CONFLICT),
  DECLARED_ACTIVITY_LOCKED("Declared activity is submitted or finished", HttpStatus.CONFLICT),
  DECLARED_ACTIVITY_UNSUBSCRIBED("Declared activity is unsubscribed", HttpStatus.CONFLICT),
  DECLARED_ACTIVITY_NOT_UNSUBSCRIBED("Declared activity is still subscribed", HttpStatus.CONFLICT),
  ASSOCIATION_ALREADY_EXIST("This association already exist", HttpStatus.CONFLICT),
  INSTITUTION_HAI_ALREADY_EXISTS(
      "An institution with this HAI already exists", HttpStatus.CONFLICT),
  GROUP_ID_SI_SCO_ALREADY_EXISTS("A group with this id_si_sco already exists", HttpStatus.CONFLICT),
  SUB_ACTIVITY_OPERATION_NOT_ALLOWED(
      "This operation is not allowed on a sub-activity", HttpStatus.CONFLICT),
  SUB_ACTIVITY_ADDITION_NOT_ALLOWED(
      "A sub-activity cannot be added to an activity with enrolled students", HttpStatus.CONFLICT),
  SUB_ACTIVITY_DELETION_NOT_ALLOWED(
      "A sub-activity cannot be deleted from an activity with enrolled students",
      HttpStatus.CONFLICT),

  // 413 Payload Too Large
  MAX_FILE_SIZE_EXCEEDED("Maximum upload size exceeded", HttpStatus.PAYLOAD_TOO_LARGE),

  // 500 Internal Server Error
  UNEXPECTED_ERROR("An unexpected error occurred", HttpStatus.INTERNAL_SERVER_ERROR),
  FILE_STORAGE_ERROR("File storage operation failed", HttpStatus.INTERNAL_SERVER_ERROR),
  CONFIGURATION_ERROR("Configuration error", HttpStatus.INTERNAL_SERVER_ERROR),
  KIT_DOWNLOAD_MEDIA_FAILED("Failed to download kit media", HttpStatus.INTERNAL_SERVER_ERROR),
  SECURITY_SERVICE_ERROR(
      "Security service failed to process the request", HttpStatus.INTERNAL_SERVER_ERROR),
  // 502 BAD_GATEWAY
  ADMIN_ROLE_GRANT_FAILED("Failed to grant the administrator role", HttpStatus.BAD_GATEWAY),

  // 503 Service Unavailable
  DEPENDENCY_CHECK_TIMEOUT("Dependency check timeout", HttpStatus.SERVICE_UNAVAILABLE),
  DEPENDENCY_CHECK_FAILED("Dependency check failed", HttpStatus.SERVICE_UNAVAILABLE),

  // 422 Unprocessable Content
  INSTITUTION_NOT_PRIMARY("Institution is not primary", HttpStatus.UNPROCESSABLE_CONTENT),

  // 400 Bad Request (default)
  WRONG_CLASS_TYPE("The class type should be different"),
  UNKNOWN_FILE_TYPE("File type is not supported"),
  INVALID_TRACE_TYPE("Invalid trace type"),
  LANGUAGE_NOT_SUPPORTED("Language not supported"),
  INVALID_ARGUMENT_TYPE("The type of the argument is invalid"),
  SKILL_NOT_ASSESSABLE("This skill cannot be assessed"),
  SKILL_NOT_SELF_DECLARABLE("This skill cannot be declared by a student"),
  TITLE_TOO_LONG("The length of the title is too long"),
  DESCRIPTION_TOO_LONG("The length of the description is too long"),
  RATING_OUT_OF_BOUNCE("Rating is out of bounce"),
  SELF_KNOWLEDGE_ELEMENTS_ARE_NOT_IN_SAME_CATEGORY(
      "Self knowledge elements are not in the same category"),
  SELF_KNOWLEDGE_CATEGORY_LIST_EMPTY("Self knowledge category list is empty"),
  SELF_KNOWLEDGE_CATEGORY_NOT_AVAILABLE("Self knowledge category not available"),
  SELF_KNOWLEDGE_CATEGORY_IS_MANDATORY("Self knowledge category is mandatory"),
  SELF_KNOWLEDGE_CATEGORY_NOT_LINKED("Self knowledge category is not linked to the student"),
  NOT_BLANK("The field {0} cannot be blank"),
  SUB_ACTIVITY_NOT_PUBLISHABLE("The sub-activity cannot be published"),
  NOT_NULL("The field {0} cannot be null"),
  TOO_LONG("The field {0} exceeds the maximum allowed length"),
  OUT_OF_RANGE("The field {0} is out of the allowed range"),
  ENRICHED_TEXT_TOO_LONG(
      "The field {0}, with its enriched content, exceeds the maximum allowed length"),
  NOT_URL("The field {0} is not a valid URL"),
  END_DATE_BEFORE_START_DATE("The end date cannot be before the start date"),
  INSTITUTION_ID_NULL("Institution id cannot be null"),
  INSTITUTION_PRIMARY_CANNOT_HAVE_PARENT(
      "A primary institution cannot be attached to a parent institution"),
  INSTITUTION_SECONDARY_REQUIRES_PARENT(
      "A secondary institution must be attached to a parent institution"),
  INSTITUTION_PARENT_MUST_BE_PRIMARY(
      "A secondary institution must be attached to a primary institution"),
  GROUP_PROGRAM_CANNOT_HAVE_PARENT("A program cannot be attached to a parent group"),
  GROUP_PROGRAM_OPTION_REQUIRES_PARENT("A program option must be attached to a parent group"),
  GROUP_PROGRAM_OPTION_PARENT_MUST_BE_PROGRAM("A program option must be attached to a program"),
  GROUP_STUDENT_GROUP_REQUIRES_PARENT("A student group must be attached to a parent group"),
  GROUP_STUDENT_GROUP_PARENT_MUST_BE_PROGRAM_OR_OPTION(
      "A student group must be attached to a program or a program option"),
  EXTERNAL_USER_AFFILIATION_CATEGORY_NOT_ALLOWED(
      "The affiliation category must be one of the external user''s categories"),
  FIRSTNAME_IS_NULL("First name cannot be null"),
  LASTNAME_IS_NULL("Last name cannot be null"),
  INVALID_DATE_FORMAT("Invalid date format. Expected format: yyyy-MM-dd."),
  ACTIVITY_DATES("Start and end dates must either be both null or both provided"),
  ACTIVITY_ASSESSMENT("Invalid activity assessment configuration"),
  SUB_ACTIVITY_FIELD_NOT_ALLOWED("The field {0} cannot be set on a sub-activity"),
  SUB_ACTIVITY_PERIOD_OUTSIDE_MAIN_ACTIVITY(
      "The period of a sub-activity must be within the period of its main activity"),
  ACTIVITY_PERIOD_EXCLUDES_SUB_ACTIVITIES(
      "The period of an activity must cover the periods of its sub-activities"),
  SUB_ACTIVITY_ORDER_MISMATCH(
      "The ordered sub-activities must be exactly the sub-activities of the activity"),
  DECLARED_ACTIVITY_START_DATE_BEFORE_SUBSCRIPTION(
      "Start date cannot be before the subscription date");

  private final String message;
  private final HttpStatus httpStatus;

  EErrorCode(String message) {
    this(message, HttpStatus.BAD_REQUEST);
  }

  EErrorCode(String message, HttpStatus httpStatus) {
    this.message = message;
    this.httpStatus = httpStatus;
  }

  public String formatMessage(Object... args) {
    return MessageFormat.format(this.message, args);
  }
}
