package ch.flottesohle.backend.partner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

import org.junit.Before;
import org.junit.Test;

public class PartnerAuthTest {

	private MutableClock clock;
	private PartnerAuth auth;

	@Before
	public void setUp() {
		clock = new MutableClock(Instant.parse("2026-11-27T10:00:00Z"));
		auth = new PartnerAuth(clock);
	}

	@Test
	public void confirmationTokenWorksOnce() {
		String token = auth.createConfirmation(42L);
		assertEquals(42L, auth.consumeConfirmation(token));
		assertNull(auth.consumeConfirmation(token));
	}

	@Test
	public void confirmationTokenExpiresAfter24Hours() {
		String token = auth.createConfirmation(42L);
		clock.advance(Duration.ofHours(24).plusSeconds(1));
		assertNull(auth.consumeConfirmation(token));
	}

	@Test
	public void unknownOrNullTokensAreRejected() {
		assertNull(auth.consumeConfirmation("unbekannt"));
		assertNull(auth.consumeConfirmation(null));
	}

	@Test
	public void loginCodeIsSixDigits() {
		String code = auth.createLoginCode("max@example.ch");
		assertNotNull(code);
		assertTrue(code.matches("\\d{6}"));
	}

	@Test
	public void loginCodeIsNotResentWithinOneMinute() {
		assertNotNull(auth.createLoginCode("max@example.ch"));
		assertNull(auth.createLoginCode("max@example.ch"));
		clock.advance(Duration.ofSeconds(61));
		assertNotNull(auth.createLoginCode("max@example.ch"));
	}

	@Test
	public void wrongLoginCodesAreRejected() {
		String code = auth.createLoginCode("max@example.ch");
		String wrong = code.equals("000000") ? "111111" : "000000";
		assertNull(auth.verifyLoginCode("max@example.ch", wrong));
		assertNull(auth.verifyLoginCode("max@example.ch", null));
	}

	@Test
	public void loginCodeExpiresAfterTenMinutes() {
		String code = auth.createLoginCode("max@example.ch");
		clock.advance(Duration.ofMinutes(10).plusSeconds(1));
		assertNull(auth.verifyLoginCode("max@example.ch", code));
	}

	@Test
	public void loginCodeIsDroppedAfterFiveWrongAttempts() {
		String code = auth.createLoginCode("max@example.ch");
		String wrong = code.equals("000000") ? "111111" : "000000";
		for (int i = 0; i < 6; i++) {
			assertNull(auth.verifyLoginCode("max@example.ch", wrong));
		}
		// auch der richtige Code ist jetzt verbraucht
		assertNull(auth.verifyLoginCode("max@example.ch", code));
	}

	@Test
	public void sessionIsValidForSevenDays() {
		String token = auth.createSession(42L);
		assertEquals(42L, auth.getSessionPartnerId(token));
		clock.advance(Duration.ofDays(6));
		assertEquals(42L, auth.getSessionPartnerId(token));
		clock.advance(Duration.ofDays(1).plusSeconds(1));
		assertNull(auth.getSessionPartnerId(token));
	}

	@Test
	public void logoutEndsSession() {
		String token = auth.createSession(42L);
		auth.logout(token);
		assertNull(auth.getSessionPartnerId(token));
	}

	@Test
	public void logoutPartnerEndsAllSessionsOfThatPartnerOnly() {
		String first = auth.createSession(42L);
		String second = auth.createSession(42L);
		String other = auth.createSession(7L);
		auth.logoutPartner(42L);
		assertNull(auth.getSessionPartnerId(first));
		assertNull(auth.getSessionPartnerId(second));
		assertEquals(7L, auth.getSessionPartnerId(other));
	}

	@Test
	public void unknownSessionTokenIsRejected() {
		assertNull(auth.getSessionPartnerId("unbekannt"));
		assertNull(auth.getSessionPartnerId(null));
	}

	/** Uhr, die im Test vorgestellt werden kann. */
	private static class MutableClock extends Clock {
		private Instant now;

		MutableClock(Instant now) {
			this.now = now;
		}

		void advance(Duration duration) {
			now = now.plus(duration);
		}

		@Override
		public ZoneId getZone() {
			return ZoneId.of("UTC");
		}

		@Override
		public Clock withZone(ZoneId zone) {
			return this;
		}

		@Override
		public Instant instant() {
			return now;
		}
	}
}
