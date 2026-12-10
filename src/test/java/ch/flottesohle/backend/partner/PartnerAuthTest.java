package ch.flottesohle.backend.partner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import ch.flottesohle.backend.partner.PartnerAuth.LoginCodeCheck;
import ch.flottesohle.backend.partner.PartnerAuth.RegistrationMailPermission;

public class PartnerAuthTest {

	private MutableClock clock;
	private PartnerAuth auth;

	@BeforeEach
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
	public void firstLoginCodeIsFourDigits() {
		String code = auth.createLoginCode("max@example.ch");
		assertNotNull(code);
		assertTrue(code.matches("\\d{4}"));
	}

	@Test
	public void loginCodeIsSixDigitsAfterFailedAttemptUntilSuccessfulLogin() {
		String code = auth.createLoginCode("max@example.ch");
		assertEquals(LoginCodeCheck.WRONG, auth.checkLoginCode("max@example.ch", wrong(code)));
		// auch Stunden später noch 6-stellig
		clock.advance(Duration.ofDays(2));
		code = auth.createLoginCode("max@example.ch");
		assertTrue(code.matches("\\d{6}"));
		assertEquals(LoginCodeCheck.OK, auth.checkLoginCode("max@example.ch", code));
		clock.advance(Duration.ofMinutes(1));
		assertTrue(auth.createLoginCode("max@example.ch").matches("\\d{4}"));
	}

	@Test
	public void loginCodeIsNotResentWithinOneMinute() {
		assertNotNull(auth.createLoginCode("max@example.ch"));
		assertNull(auth.createLoginCode("max@example.ch"));
		clock.advance(Duration.ofSeconds(61));
		assertNotNull(auth.createLoginCode("max@example.ch"));
	}

	@Test
	public void loginCodeIsAccepted() {
		String code = auth.createLoginCode("max@example.ch");
		assertEquals(LoginCodeCheck.OK, auth.checkLoginCode("Max@Example.ch ", " " + code));
		// verbraucht
		assertEquals(LoginCodeCheck.REJECTED, auth.checkLoginCode("max@example.ch", code));
	}

	@Test
	public void wrongLoginCodesAreRejected() {
		String code = auth.createLoginCode("max@example.ch");
		assertEquals(LoginCodeCheck.WRONG, auth.checkLoginCode("max@example.ch", wrong(code)));
		assertEquals(LoginCodeCheck.REJECTED, auth.checkLoginCode("max@example.ch", null));
		assertEquals(LoginCodeCheck.REJECTED, auth.checkLoginCode("unbekannt@example.ch", code));
	}

	@Test
	public void loginCodeExpiresAfterTenMinutes() {
		String code = auth.createLoginCode("max@example.ch");
		clock.advance(Duration.ofMinutes(10).plusSeconds(1));
		assertEquals(LoginCodeCheck.REJECTED, auth.checkLoginCode("max@example.ch", code));
	}

	@Test
	public void sixDigitCodeIsDroppedAfterFiveWrongAttempts() {
		String code = auth.createLoginCode("max@example.ch");
		assertEquals(LoginCodeCheck.WRONG, auth.checkLoginCode("max@example.ch", wrong(code)));
		// Fehlversuch aus dem Limit pro Adresse fallen lassen, der nächste Code bleibt trotzdem 6-stellig
		clock.advance(Duration.ofHours(1));
		code = auth.createLoginCode("max@example.ch");
		assertTrue(code.matches("\\d{6}"));
		for (int i = 0; i < PartnerAuth.MAX_ATTEMPTS; i++) {
			assertEquals(LoginCodeCheck.WRONG, auth.checkLoginCode("max@example.ch", wrong(code)));
		}
		// auch der richtige Code ist jetzt verbraucht
		assertEquals(LoginCodeCheck.REJECTED, auth.checkLoginCode("max@example.ch", code));
	}

	@Test
	public void fourDigitCodeIsDroppedAfterThreeWrongAttempts() {
		String code = auth.createLoginCode("max@example.ch");
		for (int i = 0; i < PartnerAuth.MAX_ATTEMPTS_SHORT_CODE; i++) {
			assertEquals(LoginCodeCheck.WRONG, auth.checkLoginCode("max@example.ch", wrong(code)));
		}
		assertEquals(LoginCodeCheck.REJECTED, auth.checkLoginCode("max@example.ch", code));
	}

	@Test
	public void addressIsBlockedAfterTooManyFailuresPerHour() {
		for (int i = 0; i < PartnerAuth.MAX_FAILURES_PER_ADDRESS; i++) {
			String code = auth.createLoginCode("max@example.ch");
			assertEquals(LoginCodeCheck.WRONG, auth.checkLoginCode("max@example.ch", wrong(code)));
			clock.advance(Duration.ofMinutes(1));
		}
		String code = auth.createLoginCode("max@example.ch");
		// gesperrt, auch der richtige Code wird nicht angenommen
		assertEquals(LoginCodeCheck.REJECTED, auth.checkLoginCode("max@example.ch", code));
		// andere Adressen sind nicht betroffen
		String otherCode = auth.createLoginCode("anna@example.ch");
		assertEquals(LoginCodeCheck.OK, auth.checkLoginCode("anna@example.ch", otherCode));

		clock.advance(Duration.ofHours(1));
		code = auth.createLoginCode("max@example.ch");
		assertEquals(LoginCodeCheck.OK, auth.checkLoginCode("max@example.ch", code));
	}

	@Test
	public void manyFailuresOverAllAddressesForceSixDigitCodes() {
		for (int i = 0; i < PartnerAuth.SHORT_CODE_GLOBAL_LIMIT; i++) {
			String email = "user" + i + "@example.ch";
			String code = auth.createLoginCode(email);
			assertEquals(LoginCodeCheck.WRONG, auth.checkLoginCode(email, wrong(code)));
		}
		assertTrue(auth.createLoginCode("max@example.ch").matches("\\d{6}"));
		clock.advance(Duration.ofHours(1));
		assertTrue(auth.createLoginCode("anna@example.ch").matches("\\d{4}"));
	}

	@Test
	public void manyFailuresOverAllAddressesDoNotBlockOthers() {
		for (int i = 0; i < 1000; i++) {
			String email = "user" + i + "@example.ch";
			String code = auth.createLoginCode(email);
			assertEquals(LoginCodeCheck.WRONG, auth.checkLoginCode(email, wrong(code)));
			clock.advance(Duration.ofSeconds(20));
		}
		String code = auth.createLoginCode("max@example.ch");
		assertTrue(code.matches("\\d{6}"));
		assertEquals(LoginCodeCheck.OK, auth.checkLoginCode("max@example.ch", code));
	}

	@Test
	public void loginMailsAreLimitedPerHour() {
		for (int i = 0; i < PartnerAuth.MAX_LOGIN_MAILS; i++) {
			assertNotNull(auth.createLoginCode("user" + i + "@example.ch"));
		}
		assertNull(auth.createLoginCode("max@example.ch"));
		clock.advance(Duration.ofHours(1));
		assertNotNull(auth.createLoginCode("max@example.ch"));
	}

	@Test
	public void registrationMailOnlyEveryTenMinutesPerAddress() {
		assertEquals(RegistrationMailPermission.SEND, auth.requestRegistrationMail("max@example.ch"));
		assertEquals(RegistrationMailPermission.TOO_SOON, auth.requestRegistrationMail("Max@Example.ch"));
		assertEquals(RegistrationMailPermission.SEND, auth.requestRegistrationMail("anna@example.ch"));
		clock.advance(Duration.ofMinutes(10));
		assertEquals(RegistrationMailPermission.SEND, auth.requestRegistrationMail("max@example.ch"));
	}

	@Test
	public void registrationMailsAreLimitedPerHour() {
		for (int i = 0; i < PartnerAuth.MAX_REGISTRATION_MAILS; i++) {
			assertEquals(RegistrationMailPermission.SEND, auth.requestRegistrationMail("user" + i + "@example.ch"));
		}
		assertEquals(RegistrationMailPermission.LIMIT_REACHED, auth.requestRegistrationMail("max@example.ch"));
		clock.advance(Duration.ofHours(1));
		assertEquals(RegistrationMailPermission.SEND, auth.requestRegistrationMail("max@example.ch"));
	}

	/** Ein falscher Code gleicher Länge */
	private static String wrong(String code) {
		return code.replaceAll(".", code.startsWith("0") ? "1" : "0");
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
