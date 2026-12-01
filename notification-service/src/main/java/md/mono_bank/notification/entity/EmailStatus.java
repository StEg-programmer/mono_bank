package md.mono_bank.notification.entity;

/** PENDING is the initial state while one asynchronous attempt is queued or running. */
public enum EmailStatus {
    PENDING, SENT, FAILED
}
