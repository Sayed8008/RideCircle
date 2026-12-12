package edu.ridecircle.model;

import java.time.Instant;
import java.util.List;

public record RideDraft(String publicationKey, long originId, long destinationId, String title, Instant departure,
		int durationMinutes, Instant returnDeparture, Integer returnDurationMinutes, String meetingPoint,
		String returnMeetingPoint, String transport, int capacity, long estimatedPaisa, String notes,
		boolean transportArranged, boolean plannedTrip, byte[] cover, String coverMime, List<Long> invitees) {
}
