package minhdoswe.tickgeek.module.auth.registration;

public enum PendingRegistrationStatus {
    ACTIVE,
    /** The account was created, or the email already had one (specs/004-complete-registration/data-model.md). */
    USED,
    REPLACED
}
