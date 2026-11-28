package ch.flottesohle.backend.partner;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

import org.minimalj.application.Configuration;
import org.minimalj.backend.Backend;
import org.minimalj.repository.query.By;

import ch.flottesohle.backend.MailUtil;
import ch.flottesohle.model.partner.DancePartner;

/**
 * Anmeldung der Tanzpartner: Bestätigungslinks, Einmal-Codes per Mail und Session-Tokens.
 * <p>
 * Alles nur im Speicher. Ein Neustart des Servers meldet alle Tanzpartner ab und macht offene Codes ungültig. Für eine
 * rudimentäre Suche bewusst so einfach gehalten.
 */
public class PartnerAuth {

	private static final Logger LOG = Logger.getLogger(PartnerAuth.class.getName());

	public static final String SESSION_COOKIE = "partnerSession";

	private static final Duration CONFIRMATION_VALID = Duration.ofHours(24);
	private static final Duration LOGIN_CODE_VALID = Duration.ofMinutes(10);
	private static final Duration LOGIN_CODE_RESEND_DELAY = Duration.ofMinutes(1);
	private static final Duration SESSION_VALID = Duration.ofDays(7);
	private static final int MAX_ATTEMPTS = 5;

	public static final PartnerAuth instance = new PartnerAuth(Clock.systemDefaultZone());

	private final Clock clock;
	private final SecureRandom random = new SecureRandom();

	private final Map<String, Expiring<Object>> confirmations = new HashMap<>();
	private final Map<String, LoginCode> loginCodes = new HashMap<>();
	private final Map<String, Expiring<Object>> sessions = new HashMap<>();

	PartnerAuth(Clock clock) {
		this.clock = clock;
	}

	private static class Expiring<T> {
		private final T value;
		private final Instant expires;

		Expiring(T value, Instant expires) {
			this.value = value;
			this.expires = expires;
		}

		T value() {
			return value;
		}

		boolean isValid(Instant now) {
			return now.isBefore(expires);
		}
	}

	private static class LoginCode {
		final String code;
		final Instant expires;
		final Instant sentAt;
		int attempts;

		LoginCode(String code, Instant sentAt, Instant expires) {
			this.code = code;
			this.sentAt = sentAt;
			this.expires = expires;
		}
	}

	private String randomToken(int bytes) {
		byte[] data = new byte[bytes];
		random.nextBytes(data);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(data);
	}

	// Bestätigungslink

	/**
	 * @return Token für den Bestätigungslink, gültig für 24 Stunden
	 */
	public synchronized String createConfirmation(Object partnerId) {
		String token = randomToken(24);
		confirmations.put(token, new Expiring<>(partnerId, Instant.now(clock).plus(CONFIRMATION_VALID)));
		return token;
	}

	/**
	 * Verbraucht den Token. Ein Token funktioniert nur einmal.
	 *
	 * @return id des Tanzpartners oder null, wenn der Token unbekannt oder abgelaufen ist
	 */
	public synchronized Object consumeConfirmation(String token) {
		if (token == null) {
			return null;
		}
		Expiring<Object> confirmation = confirmations.remove(token);
		return confirmation != null && confirmation.isValid(Instant.now(clock)) ? confirmation.value() : null;
	}

	// Einmal-Code per Mail

	/**
	 * Erzeugt einen 6-stelligen Einmal-Code. Pro Adresse wird höchstens alle 60 Sekunden ein neuer Code erzeugt.
	 *
	 * @return der Code oder null, wenn gerade keiner erzeugt werden darf
	 */
	public synchronized String createLoginCode(String email) {
		Instant now = Instant.now(clock);
		String key = normalize(email);
		LoginCode existing = loginCodes.get(key);
		if (existing != null && now.isBefore(existing.sentAt.plus(LOGIN_CODE_RESEND_DELAY))) {
			return null;
		}
		String code = String.format("%06d", random.nextInt(1_000_000));
		loginCodes.put(key, new LoginCode(code, now, now.plus(LOGIN_CODE_VALID)));
		return code;
	}

	/**
	 * Prüft den Code. Nach fünf Fehlversuchen oder bei Erfolg ist der Code verbraucht.
	 *
	 * @return id des Tanzpartners oder null
	 */
	public synchronized Object verifyLoginCode(String email, String code) {
		String key = normalize(email);
		LoginCode loginCode = loginCodes.get(key);
		if (loginCode == null || code == null) {
			return null;
		}
		Instant now = Instant.now(clock);
		if (now.isAfter(loginCode.expires) || ++loginCode.attempts > MAX_ATTEMPTS) {
			loginCodes.remove(key);
			return null;
		}
		if (!loginCode.code.equals(code.trim())) {
			return null;
		}
		loginCodes.remove(key);
		return findPartnerIdByEmail(key);
	}

	/**
	 * Nur im Dev-Modus: Anmeldung ohne Code für eine bestätigte Adresse. Im Produktivbetrieb immer null.
	 *
	 * @return id des Tanzpartners oder null
	 */
	public Object devLogin(String email) {
		if (!Configuration.isDevModeActive()) {
			return null;
		}
		return findPartnerIdByEmail(normalize(email));
	}

	/**
	 * Schickt einen Login-Code an eine bestätigte Adresse. Antwort ist immer gleich, damit man nicht erraten kann,
	 * welche Adressen registriert sind.
	 */
	public void requestLogin(String email) {
		Object partnerId = findPartnerIdByEmail(normalize(email));
		if (partnerId == null) {
			return;
		}
		String code = createLoginCode(email);
		if (code == null) {
			LOG.info("Login-Code für " + email + " nicht erneut gesendet (zu früh)");
			return;
		}
		MailUtil.instance.sendText(email, null, "Flotte Sohle Login-Code",
				"Ihr Login-Code lautet: " + code + "\n\nDer Code ist 10 Minuten gültig. Falls Sie keinen Login angefordert haben, können Sie diese E-Mail ignorieren.");
	}

	// Session

	/**
	 * @return Session-Token für das Cookie, gültig für 7 Tage
	 */
	public synchronized String createSession(Object partnerId) {
		String token = randomToken(32);
		sessions.put(token, new Expiring<>(partnerId, Instant.now(clock).plus(SESSION_VALID)));
		return token;
	}

	/**
	 * @return id des angemeldeten Tanzpartners oder null
	 */
	public synchronized Object getSessionPartnerId(String token) {
		if (token == null) {
			return null;
		}
		Expiring<Object> session = sessions.get(token);
		if (session == null) {
			return null;
		}
		if (!session.isValid(Instant.now(clock))) {
			sessions.remove(token);
			return null;
		}
		return session.value();
	}

	public synchronized void logout(String token) {
		if (token != null) {
			sessions.remove(token);
		}
	}

	/**
	 * Meldet alle Sessions eines Tanzpartners ab, zum Beispiel nach dem Löschen des Kontos.
	 */
	public synchronized void logoutPartner(Object partnerId) {
		sessions.values().removeIf(session -> session.value().equals(partnerId));
	}

	// Hilfsmethoden

	private static String normalize(String email) {
		return email == null ? "" : email.trim().toLowerCase();
	}

	private static Object findPartnerIdByEmail(String email) {
		if (email.isEmpty()) {
			return null;
		}
		List<DancePartner> partners = Backend.find(DancePartner.class, By.field(DancePartner.$.email, email));
		for (DancePartner partner : partners) {
			if (partner.lastVerified != null && normalize(partner.email).equals(email)) {
				return partner.id;
			}
		}
		return null;
	}
}
