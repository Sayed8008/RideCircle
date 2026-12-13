package edu.ridecircle.service;

import java.math.*;
import java.util.*;

public final class Fares {
	private Fares() {
	}

	public static long paisa(BigDecimal taka) {
		if (taka == null || taka.signum() < 0)
			throw new IllegalArgumentException("Invalid amount");
		return taka.movePointRight(2).longValueExact();
	}

	public static BigDecimal taka(long paisa) {
		return BigDecimal.valueOf(paisa, 2);
	}

	public static BigDecimal share(long totalPaisa, int count) {
		if (totalPaisa < 0 || count < 1)
			throw new IllegalArgumentException("Invalid total or participant count");
		return taka(totalPaisa).divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP);
	}

	public static int savingsPercent(int count) {
		if (count < 1)
			throw new IllegalArgumentException("Participant count must be positive");
		return (int) Math.round(100.0 * (count - 1) / count);
	}

	public static Map<Long, Long> finalShares(long totalPaisa, Collection<Long> confirmedIds) {
		if (totalPaisa < 0 || confirmedIds.isEmpty())
			throw new IllegalArgumentException("No participants");
		List<Long> ids = new ArrayList<>(confirmedIds);
		Collections.sort(ids);
		long base = totalPaisa / ids.size(), remainder = totalPaisa % ids.size();
		Map<Long, Long> result = new LinkedHashMap<>();
		for (long id : ids)
			result.put(id, base + (remainder-- > 0 ? 1 : 0));
		return result;
	}
}
