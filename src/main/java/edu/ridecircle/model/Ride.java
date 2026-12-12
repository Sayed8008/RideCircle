package edu.ridecircle.model;

import java.time.Instant;

public record Ride(long id, long hostId, long originId, long destinationId, String title, Instant departure,
		int durationMinutes, Instant returnDeparture, Integer returnDurationMinutes, String meetingPoint,
		String returnMeetingPoint, String transport, int capacity, long estimatedPaisa, Long actualPaisa,
		String notes, boolean transportArranged, RideStatus status, int confirmedCount, boolean plannedTrip,
		Instant outboundFinished, Instant returnFinished) {
	public Instant finalArrival() {
		return (returnDeparture == null ? departure : returnDeparture)
				.plusSeconds(60L * (returnDurationMinutes == null ? durationMinutes : returnDurationMinutes));
	}
}
