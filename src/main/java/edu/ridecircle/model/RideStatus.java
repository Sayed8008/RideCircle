package edu.ridecircle.model;

/** The persisted journey lifecycle; names match the database ENUM values. */
public enum RideStatus {
	OPEN, IN_PROGRESS, COMPLETED, CANCELLED, INTERRUPTED, EXPIRED;

	public boolean isTerminal() {
		return this == COMPLETED || this == CANCELLED || this == INTERRUPTED || this == EXPIRED;
	}
}
