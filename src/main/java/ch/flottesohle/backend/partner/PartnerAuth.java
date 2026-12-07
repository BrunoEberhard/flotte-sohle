package ch.flottesohle.backend.partner;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.Base64;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

import org.minimalj.application.Configuration;
import org.minimalj.backend.Backend;
import org.minimalj.repository.query.By;

import ch.flottesohle.backend.MailUtil;
import ch.flottesohle.model.partner.DancePartner;
import ch.flottesohle.model.partner.DancePartnerSession;

/**
 * Anmeldung der Tanzpartner: Bestätigungslinks, Einmal-Codes per Mail und Session-Tokens.
 * <p>
 * Alles nur im Speicher. Ein Neustart des Servers meldet alle Tanzpartner ab und macht offene Codes ungültig. Für eine
 * rudimentäre Suche bewusst so einfach gehalten.
 * <p>
 * Schutz gegen Durchprobieren der Login-Codes:
 * <ul>
 * <li>Der Code ist nur 4-stellig, solange die Adresse seit der letzten erfolgreichen Anmeldung keinen Fehlversuch
 * hatte. Nach einem Neustart sind wieder alle Adressen ohne Fehlversuch. Ein 4-stelliger Code erlaubt nur
 * {@value #MAX_ATTEMPTS_SHORT_CODE} Versuche. Danach gibt es nur noch 6-stellige Codes mit {@value #MAX_ATTEMPTS}
 * Versuchen.</li>
 * <li>Pro Adresse höchstens {@value #MAX_FAILURES_PER_ADDRESS} Fehlversuche pro Stunde, danach wird kein Code mehr
 * geprüft. Pro Adresse und Tag sind so höchstens 120 Versuche auf 6-stellige Codes möglich.</li>
 * <li>Über alle Adressen: ab {@value #SHORT_CODE_GLOBAL_LIMIT} Fehlversuchen pro Stunde gibt es für alle nur noch
 * 6-stellige Codes. Gesperrt wird global bewusst nicht, sonst könnte ein Angreifer mit ein paar eigenen Adressen die
 * Anmeldung für alle blockieren.</li>
 * </ul>
 * Schutz gegen Fluten mit Anfragen (Mails an fremde Adressen, Wachsen von Datenbank und Speicher):
 * <ul>
 * <li>Höchstens {@value #MAX_LOGIN_MAILS} Login-Codes und {@value #MAX_REGISTRATION_MAILS} Registrierungs-Mails pro
 * Stunde über alle Adressen, pro Adresse höchstens eine Registrierungs-Mail alle 10 Minuten.</li>
 * <li>Abgelaufene Bestätigungslinks, Codes und Zähler werden laufend aufgeräumt.</li>
 * </ul>
 * Eine Flut von HTTP-Anfragen an sich muss vor der Applikation (Webserver) abgefangen werden.
 */
public class PartnerAuth {

	private static final Logger LOG = Logger.getLogger(PartnerAuth.class.getName());

	public static final String SESSION_COOKIE = "partnerSession";

	private static final Duration CONFIRMATION_VALID = Duration.ofHours(24);
	private static final Duration LOGIN_CODE_VALID = Duration.ofMinutes(10);
	private static final Duration LOGIN_CODE_RESEND_DELAY = Duration.ofMinutes(1);
	private static final Duration SESSION_VALID = Duration.ofDays(7);
	/** Dauer, wenn der Tänzer "Eingeloggt bleiben" gewählt hat. */
	public static final Duration REMEMBER_VALID = Duration.ofDays(90);
	static final int MAX_ATTEMPTS = 5;
	static final int MAX_ATTEMPTS_SHORT_CODE = 3;
	/** Zeitfenster für alle Limits */
	private static final Duration WINDOW = Duration.ofHours(1);
	static final int MAX_FAILURES_PER_ADDRESS = 5;
	static final int SHORT_CODE_GLOBAL_LIMIT = 10;
	static final int MAX_LOGIN_MAILS = 200;
	static final int MAX_REGISTRATION_MAILS = 50;
	private static final Duration REGISTRATION_RESEND_DELAY = Duration.ofMinutes(10);

	public static final PartnerAuth instance = new PartnerAuth(Clock.systemDefaultZone());

	private final Clock clock;
	private final SecureRandom random = new SecureRandom();

	private final Map<String, Expiring<Object>> confirmations = new HashMap<>();
	private final Map<String, LoginCode> loginCodes = new HashMap<>();
	/** Zeitpunkte der Fehlversuche der letzten Stunde, pro Adresse und über alle Adressen. */
	private final Map<String, Deque<Instant>> failures = new HashMap<>();
	private final Deque<Instant> globalFailures = new ArrayDeque<>();
	/** Adressen mit einem Fehlversuch seit der letzten erfolgreichen Anmeldung. Sie bekommen nur 6-stellige Codes. */
	private final Set<String> failedSinceLogin = new HashSet<>();
	/** Zeitpunkte der gesendeten Mails der letzten Stunde */
	private final Deque<Instant> loginMails = new ArrayDeque<>();
	private final Deque<Instant> registrationMails = new ArrayDeque<>();
	private final Map<String, Instant> lastRegistrationMail = new HashMap<>();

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
		final int maxAttempts;
		int attempts;

		LoginCode(String code, Instant sentAt, Instant expires, int maxAttempts) {
			this.code = code;
			this.sentAt = sentAt;
			this.expires = expires;
			this.maxAttempts = maxAttempts;
		}
	}

	enum LoginCodeCheck {
		/** Code richtig */
		OK,
		/** Code falsch, zählt als Fehlversuch */
		WRONG,
		/** kein gültiger Code vorhanden oder Prüfung wegen zu vieler Fehlversuche gesperrt */
		REJECTED
	}

	public enum RegistrationMailPermission {
		/** Mail darf gesendet werden, sie ist bereits gezählt */
		SEND,
		/** an diese Adresse ging vor kurzem schon eine Mail */
		TOO_SOON,
		/** zu viele Registrierungs-Mails über alle Adressen */
		LIMIT_REACHED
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
		Instant now = Instant.now(clock);
		confirmations.values().removeIf(confirmation -> !confirmation.isValid(now));
		String token = randomToken(24);
		confirmations.put(token, new Expiring<>(partnerId, now.plus(CONFIRMATION_VALID)));
		return token;
	}

	/**
	 * Muss vor dem Speichern einer Registrierung aufgerufen werden. Bei {@link RegistrationMailPermission#SEND} ist die
	 * Mail bereits gezählt.
	 */
	public synchronized RegistrationMailPermission requestRegistrationMail(String email) {
		Instant now = Instant.now(clock);
		String key = normalize(email);
		lastRegistrationMail.values().removeIf(sent -> !now.isBefore(sent.plus(REGISTRATION_RESEND_DELAY)));
		if (lastRegistrationMail.containsKey(key)) {
			return RegistrationMailPermission.TOO_SOON;
		}
		if (!tryAdd(registrationMails, MAX_REGISTRATION_MAILS, now)) {
			return RegistrationMailPermission.LIMIT_REACHED;
		}
		lastRegistrationMail.put(key, now);
		return RegistrationMailPermission.SEND;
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
	 * Erzeugt einen Einmal-Code. 4-stellig, wenn die Adresse seit der letzten erfolgreichen Anmeldung keinen Fehlversuch
	 * hatte und gerade keine auffällig vielen Fehlversuche über alle Adressen vorkommen, sonst 6-stellig. Pro Adresse wird
	 * höchstens alle 60 Sekunden ein neuer Code erzeugt, über alle Adressen höchstens {@value #MAX_LOGIN_MAILS} pro
	 * Stunde.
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
		if (!tryAdd(loginMails, MAX_LOGIN_MAILS, now)) {
			return null;
		}
		loginCodes.values().removeIf(loginCode -> now.isAfter(loginCode.expires));
		boolean shortCode = !failedSinceLogin.contains(key) && recent(globalFailures, now) < SHORT_CODE_GLOBAL_LIMIT;
		String code = shortCode ? String.format("%04d", random.nextInt(10_000)) : String.format("%06d", random.nextInt(1_000_000));
		loginCodes.put(key, new LoginCode(code, now, now.plus(LOGIN_CODE_VALID), shortCode ? MAX_ATTEMPTS_SHORT_CODE : MAX_ATTEMPTS));
		return code;
	}

	/**
	 * Prüft den Code. Nach zu vielen Fehlversuchen oder bei Erfolg ist der Code verbraucht. Ist die Adresse wegen zu
	 * vieler Fehlversuche gesperrt, wird der Code gar nicht verglichen.
	 */
	synchronized LoginCodeCheck checkLoginCode(String email, String code) {
		String key = normalize(email);
		LoginCode loginCode = loginCodes.get(key);
		if (loginCode == null || code == null) {
			return LoginCodeCheck.REJECTED;
		}
		Instant now = Instant.now(clock);
		if (now.isAfter(loginCode.expires) || ++loginCode.attempts > loginCode.maxAttempts) {
			loginCodes.remove(key);
			return LoginCodeCheck.REJECTED;
		}
		Deque<Instant> addressFailures = failures.get(key);
		if (addressFailures != null && recent(addressFailures, now) >= MAX_FAILURES_PER_ADDRESS) {
			return LoginCodeCheck.REJECTED;
		}
		if (!loginCode.code.equals(code.trim())) {
			addFailure(key, now);
			return LoginCodeCheck.WRONG;
		}
		loginCodes.remove(key);
		failedSinceLogin.remove(key);
		return LoginCodeCheck.OK;
	}

	/**
	 * @return id des Tanzpartners oder null
	 */
	public Object verifyLoginCode(String email, String code) {
		return checkLoginCode(email, code) == LoginCodeCheck.OK ? findPartnerIdByEmail(normalize(email)) : null;
	}

	private void addFailure(String key, Instant now) {
		globalFailures.addLast(now);
		if (recent(globalFailures, now) == SHORT_CODE_GLOBAL_LIMIT) {
			LOG.warning("Viele falsche Login-Codes über alle Adressen, es gibt bis auf weiteres nur noch 6-stellige Codes");
		}
		failedSinceLogin.add(key);
		Deque<Instant> addressFailures = failures.computeIfAbsent(key, k -> new ArrayDeque<>());
		addressFailures.addLast(now);
		if (addressFailures.size() == MAX_FAILURES_PER_ADDRESS) {
			LOG.warning("Zu viele falsche Login-Codes für " + key + ", Adresse für eine Stunde gesperrt");
		}
		// Adressen ohne Fehlversuche in der letzten Stunde vergessen, damit die Map nicht wächst
		failures.values().removeIf(deque -> recent(deque, now) == 0);
	}

	/**
	 * Fügt einen Zeitpunkt hinzu, wenn das Limit für die letzte Stunde noch nicht erreicht ist.
	 *
	 * @return false, wenn das Limit erreicht ist
	 */
	private static boolean tryAdd(Deque<Instant> deque, int limit, Instant now) {
		if (recent(deque, now) >= limit) {
			return false;
		}
		deque.addLast(now);
		if (deque.size() == limit) {
			LOG.warning("Limit von " + limit + " Mails pro Stunde erreicht, bis auf weiteres werden keine solchen Mails mehr gesendet");
		}
		return true;
	}

	/**
	 * Entfernt Einträge, die älter als eine Stunde sind.
	 *
	 * @return Anzahl Einträge in der letzten Stunde
	 */
	private static int recent(Deque<Instant> deque, Instant now) {
		Instant limit = now.minus(WINDOW);
		while (!deque.isEmpty() && !deque.peekFirst().isAfter(limit)) {
			deque.removeFirst();
		}
		return deque.size();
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
			LOG.fine("Login-Code für " + email + " nicht gesendet (zu früh oder Limit erreicht)");
			return;
		}
		MailUtil.instance.sendText(email, null, "Flotte Sohle Login-Code",
				"Ihr Login-Code lautet: " + code + "\n\nDer Code ist 10 Minuten gültig. Falls Sie keinen Login angefordert haben, können Sie diese E-Mail ignorieren.");
	}

	// Session (in der Datenbank, damit "Eingeloggt bleiben" einen Neustart übersteht)

	/**
	 * @return Session-Token für das Cookie, gültig für 7 Tage
	 */
	public synchronized String createSession(Object partnerId) {
		return createSession(partnerId, false);
	}

	/**
	 * @param remember true für "Eingeloggt bleiben": Session gilt 90 Tage statt 7
	 * @return Session-Token
	 */
	public synchronized String createSession(Object partnerId, boolean remember) {
		String token = randomToken(32);
		Duration valid = remember ? REMEMBER_VALID : SESSION_VALID;
		DancePartnerSession session = new DancePartnerSession();
		session.partner = Backend.read(DancePartner.class, partnerId);
		session.token = token;
		session.expires = LocalDateTime.now(clock).plus(valid);
		Backend.insert(session);
		return token;
	}

	/**
	 * @return id des angemeldeten Tanzpartners oder null
	 */
	public synchronized Object getSessionPartnerId(String token) {
		DancePartnerSession session = findSession(token);
		if (session == null) {
			return null;
		}
		if (!LocalDateTime.now(clock).isBefore(session.expires)) {
			Backend.delete(session);
			return null;
		}
		return session.partner != null ? session.partner.id : null;
	}

	public synchronized void logout(String token) {
		DancePartnerSession session = findSession(token);
		if (session != null) {
			Backend.delete(session);
		}
	}

	/**
	 * Meldet alle Sessions eines Tanzpartners ab. Muss vor dem Löschen des Tanzpartners aufgerufen werden.
	 */
	public synchronized void logoutPartner(Object partnerId) {
		for (DancePartnerSession session : Backend.find(DancePartnerSession.class, By.ALL)) {
			if (session.partner != null && String.valueOf(session.partner.id).equals(String.valueOf(partnerId))) {
				Backend.delete(session);
			}
		}
	}

	private static DancePartnerSession findSession(String token) {
		if (token == null) {
			return null;
		}
		List<DancePartnerSession> sessions = Backend.find(DancePartnerSession.class, By.field(DancePartnerSession.$.token, token));
		return sessions.isEmpty() ? null : sessions.get(0);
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
