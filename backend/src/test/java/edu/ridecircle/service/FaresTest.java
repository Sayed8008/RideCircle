package edu.ridecircle.service;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class FaresTest {
	@Test
	void prospectiveAndConfirmedShares() {
		assertEquals(new BigDecimal("100.00"), Fares.share(30000, 3));
		assertEquals(67, Fares.savingsPercent(3));
		assertEquals(new BigDecimal("150.00"), Fares.share(30000, 2));
		assertEquals(50, Fares.savingsPercent(2));
	}

	@Test
	void exactSplitPreservesEveryPaisa() {
		var shares = Fares.finalShares(10001, List.of(9L, 2L, 5L));
		assertEquals(10001, shares.values().stream().mapToLong(Long::longValue).sum());
		assertEquals(3334, shares.get(2L));
		assertEquals(3334, shares.get(5L));
		assertEquals(3333, shares.get(9L));
	}

	@Test
	void moneyRejectsExtraDecimals() {
		assertThrows(ArithmeticException.class, () -> Fares.paisa(new BigDecimal("3.001")));
	}
}
