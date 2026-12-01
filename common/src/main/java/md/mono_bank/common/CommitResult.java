package md.mono_bank.common;

/** Indicates whether this transaction performed the state transition or observed an earlier completion. */
public record CommitResult<T>(T value, boolean changed) {
}
