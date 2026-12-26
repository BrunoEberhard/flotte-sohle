package ch.flottesohle;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.minimalj.application.Configuration;
import org.minimalj.backend.Backend;
import org.minimalj.frontend.impl.web.Cookies.CookieAttributes;
import org.minimalj.frontend.impl.web.Cookies.CookieExpiration;
import org.minimalj.repository.query.By;
import org.minimalj.thymeleaf.ThymeRequest;
import org.minimalj.util.StringUtils;

import ch.flottesohle.backend.FlotteSohleRepository;
import ch.flottesohle.backend.partner.PartnerAuth;
import ch.flottesohle.backend.partner.PartnerConfirmTransaction;
import ch.flottesohle.backend.partner.MarkDancePartnerMessageReadTransaction;
import ch.flottesohle.backend.partner.PartnerDeleteTransaction;
import ch.flottesohle.backend.partner.PartnerEventTransaction;
import ch.flottesohle.backend.partner.PartnerRegisterTransaction;
import ch.flottesohle.backend.partner.PartnerUpdateTransaction;
import ch.flottesohle.backend.partner.SendDancePartnerMessageTransaction;
import ch.flottesohle.model.DanceEvent;
import ch.flottesohle.model.partner.DancePartner;
import ch.flottesohle.model.partner.DancePartner.DancePartnerEvent;
import ch.flottesohle.model.partner.DancePartner.DancePartnerEvent.DancePartnerEventType;
import ch.flottesohle.model.partner.DancePartner.DancePartnerGender;
import ch.flottesohle.model.partner.DancePartner.DancePartnerInterest;
import ch.flottesohle.model.partner.DancePartner.DancePartnerLevel;
import ch.flottesohle.model.partner.DancePartnerMessage;

/**
 * HTML-Seiten der Tanzpartner-Suche (öffentliche Site, nicht Minimal-J). Routen unter /partner.html und /partner/…
 * Formulare werden per POST abgeschickt, das Feld <code>action</code> entscheidet, was passiert. Nach einem POST wird
 * die Antwort direkt gerendert (ThymeRequest kann nicht umleiten). Wird keine Antwort gesendet (Ausloggen), zeigt
 * FlotteSohleThymeHandler die Liste der Anlässe.
 */
public class PartnerPages {

	private static final DateTimeFormatter dateFormat = DateTimeFormatter.ofPattern("d.M.yyyy");
	private static final DateTimeFormatter shortDateFormat = DateTimeFormatter.ofPattern("d.M.");

	private PartnerPages() {
	}

	public static void handle(ThymeRequest request) {
		String path = request.getPath();
		String action = request.getParameter("action");
		// für das Untermenü auf jeder Seite
		request.put("loggedIn", currentPartnerId(request) != null);
		// der Eintrag der aktuellen Seite wird im Untermenü nicht angezeigt
		request.put("menuPath", path);
		if (path.equals("/partner.html")) {
			list(request);
		} else if (path.equals("/partner/register")) {
			register(request, action);
		} else if (path.equals("/partner/confirm")) {
			confirm(request);
		} else if (path.equals("/partner/login")) {
			login(request, action);
		} else if (path.equals("/partner/messages")) {
			inbox(request, null);
		} else if (path.equals("/partner/message/new")) {
			compose(request, action);
		} else if (path.equals("/partner/message")) {
			thread(request, action);
		} else if (path.equals("/partner/logout")) {
			logout(request);
		} else if (path.equals("/partner/profile")) {
			profile(request, action);
		} else if (path.equals("/partner/events")) {
			events(request, action);
		} else {
			message(request, 404, "Seite nicht gefunden.");
		}
	}

	// Liste

	/**
	 * Tänzer, die öffentlich sichtbar sind: bestätigt und in den letzten 12 Monaten bestätigt (sonst ist die Adresse
	 * vermutlich nicht mehr aktiv).
	 */
	private static List<DancePartner> visiblePartners() {
		LocalDateTime validSince = LocalDateTime.now().minusMonths(12);
		List<DancePartner> result = new ArrayList<>();
		for (DancePartner partner : Backend.find(DancePartner.class, By.ALL.order(DancePartner.$.name))) {
			if (partner.lastVerified != null && !partner.lastVerified.isBefore(validSince)) {
				result.add(partner);
			}
		}
		return result;
	}

	/**
	 * Für die Anlass-Seite: sichtbare Tänzer, die für diesen Anlass jemanden suchen bzw. dabei sind.
	 */
	public static void putEventPartners(ThymeRequest request, DanceEvent event) {
		String eventId = String.valueOf(event.id);
		List<PartnerView> searching = new ArrayList<>();
		List<PartnerView> attending = new ArrayList<>();
		for (DancePartner partner : visiblePartners()) {
			for (DancePartnerEvent partnerEvent : partner.events) {
				if (partnerEvent.danceEvent != null && eventId.equals(String.valueOf(partnerEvent.danceEvent.id))) {
					if (partnerEvent.type == DancePartnerEventType.searchPartner) {
						searching.add(PartnerView.of(partner));
					} else {
						attending.add(PartnerView.of(partner));
					}
					break;
				}
			}
		}
		request.put("searchingPartners", searching);
		request.put("attendingPartners", attending);
	}

	/**
	 * Für die Startseite: Anzahl sichtbarer Tänzer pro Anlass (id als String). Anlässe ohne Tänzer fehlen in der Map.
	 */
	public static void putPartnerCounts(ThymeRequest request) {
		Map<String, Set<String>> partnersByEvent = new HashMap<>();
		for (DancePartner partner : visiblePartners()) {
			for (DancePartnerEvent partnerEvent : partner.events) {
				if (partnerEvent.danceEvent != null) {
					partnersByEvent.computeIfAbsent(String.valueOf(partnerEvent.danceEvent.id), k -> new HashSet<>())
							.add(String.valueOf(partner.id));
				}
			}
		}
		Map<String, Integer> counts = new HashMap<>();
		for (Map.Entry<String, Set<String>> entry : partnersByEvent.entrySet()) {
			counts.put(entry.getKey(), entry.getValue().size());
		}
		request.put("partnerCounts", counts);
	}

	private static void list(ThymeRequest request) {
		Object me = currentPartnerId(request);
		List<PartnerView> views = new ArrayList<>();
		for (DancePartner partner : visiblePartners()) {
			views.add(PartnerView.of(partner));
		}
		request.put("partners", views);
		request.put("loggedIn", me != null);
		request.put("currentId", me == null ? "" : String.valueOf(me));
		request.sendResponse("partner.html");
	}

	// Anmeldung

	private static void register(ThymeRequest request, String action) {
		DancePartner partner = new DancePartner();
		if ("register".equals(action)) {
			partner = readForm(request);
			boolean accepted = request.getParameter("accept") != null;
			request.put("accepted", accepted);
			String error = accepted ? Backend.execute(new PartnerRegisterTransaction(partner, baseUrl())) : "Bitte bestätigen Sie die Bedingungen.";
			if (error == null) {
				message(request, 200, "Wir haben Ihnen eine Bestätigungsmail geschickt. Bitte klicken Sie den Link darin an, damit Sie in der Liste erscheinen.");
				return;
			}
			request.put("error", error);
		}
		showRegisterForm(request, partner);
	}

	private static void showRegisterForm(ThymeRequest request, DancePartner partner) {
		putFields(request, partner);
		request.sendResponse("partner_register.html");
	}

	/**
	 * Werte für das gemeinsame Formular-Fragment partner_fields.html
	 */
	private static void putFields(ThymeRequest request, DancePartner partner) {
		request.put("partner", partner);
		request.put("genders", genderOptions(partner.gender));
		request.put("levelsDisco", levelOptions(partner.levelDisco));
		request.put("levelsStandard", levelOptions(partner.levelStandard));
		request.put("levelsSalsa", levelOptions(partner.levelSalsa));
		request.put("levelsTango", levelOptions(partner.levelTango));
		request.put("levelsWcs", levelOptions(partner.levelWcs));
		request.put("levelsKizomba", levelOptions(partner.levelKizomba));
		request.put("interests", interestOptions(partner.interests));
		request.put("countries", countryOptions(partner.country));
		request.put("currentYear", LocalDate.now().getYear());
	}

	private static void confirm(ThymeRequest request) {
		Object partnerId = Backend.execute(new PartnerConfirmTransaction(request.getParameter("token")));
		if (partnerId == null) {
			message(request, 200, "Der Bestätigungslink ist ungültig oder abgelaufen.");
			return;
		}
		// Nach der Bestätigung direkt anmelden, ohne zweiten Login
		String token = PartnerAuth.instance.createSession(partnerId);
		setSessionCookie(request, token, false);
		// Cookie ist in dieser Anfrage noch nicht lesbar, daher die id direkt übergeben
		// Gleich zu den Anlässen, damit sich der Tänzer dort eintragen kann
		showEvents(request, partnerId, "Ihre E-Mail-Adresse ist bestätigt. Sie sind jetzt angemeldet.", null);
	}

	// Login

	/**
	 * Der Parameter <code>to</code> (Empfänger einer Nachricht) wird durch die Schritte der Anmeldung mitgegeben. Ist er
	 * gesetzt, geht es nach der Anmeldung direkt zur neuen Nachricht an diesen Empfänger.
	 */
	private static void login(ThymeRequest request, String action) {
		String to = emptyToNull(request.getParameter("to"));
		request.put("to", to);
		if ("email".equals(action)) {
			String email = trim(request.getParameter("email"));
			PartnerAuth.instance.requestLogin(email);
			showLoginCodeStep(request, email, "Falls die Adresse für die Tanzpartner-Suche bestätigt ist, haben wir Ihnen einen Code geschickt.", null);
		} else if ("code".equals(action)) {
			String email = trim(request.getParameter("email"));
			Object partnerId = PartnerAuth.instance.verifyLoginCode(email, request.getParameter("code"));
			if (partnerId == null) {
				showLoginCodeStep(request, email, null, "Der Code ist ungültig oder abgelaufen.");
				return;
			}
			boolean remember = request.getParameter("remember") != null;
			String token = PartnerAuth.instance.createSession(partnerId, remember);
			setSessionCookie(request, token, remember);
			// Cookie ist in dieser Anfrage noch nicht lesbar, daher die id direkt übergeben
			showAfterLogin(request, partnerId, to);
		} else if ("dev".equals(action)) {
			Object partnerId = PartnerAuth.instance.devLogin(trim(request.getParameter("email")));
			if (partnerId == null) {
				showLoginForm(request, "Dieser Tänzer ist nicht bestätigt oder existiert nicht.");
				return;
			}
			boolean remember = request.getParameter("remember") != null;
			setSessionCookie(request, PartnerAuth.instance.createSession(partnerId, remember), remember);
			showAfterLogin(request, partnerId, to);
		} else if (currentPartnerId(request) != null) {
			// schon angemeldet, z.B. über den Link in einer Benachrichtigung
			showAfterLogin(request, currentPartnerId(request), to);
		} else {
			showLoginForm(request, null);
		}
	}

	private static void showAfterLogin(ThymeRequest request, Object partnerId, String to) {
		if (to != null) {
			// Session wurde in dieser Anfrage gesetzt und ist noch nicht lesbar
			request.put("loggedIn", true);
			// Untermenü wie auf der angezeigten Seite, nicht wie auf dem Login
			request.put("menuPath", "/partner/message/new");
			showCompose(request, to, "", "", null);
		} else {
			request.put("menuPath", "/partner/messages");
			showInbox(request, partnerId, null);
		}
	}

	private static void showLoginForm(ThymeRequest request, String error) {
		boolean devMode = Configuration.isDevModeActive();
		request.put("codeStep", false);
		request.put("email", "");
		request.put("devLogin", devMode);
		request.put("devUsers", devMode ? devUsers() : new ArrayList<Option>());
		request.put("error", error);
		request.sendResponse("partner_login.html");
	}

	/**
	 * Nur im Dev-Modus: bestätigte Tänzer zur Auswahl beim Login.
	 */
	private static List<Option> devUsers() {
		List<Option> options = new ArrayList<>();
		for (DancePartner partner : Backend.find(DancePartner.class, By.ALL.order(DancePartner.$.name))) {
			if (partner.lastVerified != null && partner.email != null) {
				options.add(new Option(partner.email, partner.name + " (" + partner.email + ")", false));
			}
		}
		return options;
	}

	private static void showLoginCodeStep(ThymeRequest request, String email, String message, String error) {
		request.put("codeStep", true);
		request.put("email", email);
		request.put("message", message);
		request.put("error", error);
		request.sendResponse("partner_login.html");
	}

	// Profil

	/**
	 * Sendet keine Antwort, der Aufrufer zeigt danach die Liste der Anlässe.
	 */
	private static void logout(ThymeRequest request) {
		PartnerAuth.instance.logout(request.getCookies().get(PartnerAuth.SESSION_COOKIE));
		clearSessionCookie(request);
	}

	private static void profile(ThymeRequest request, String action) {
		Object partnerId = currentPartnerId(request);
		if (partnerId == null) {
			message(request, 200, "Bitte melden Sie sich zuerst an.");
			return;
		}
		if ("delete".equals(action)) {
			Backend.execute(new PartnerDeleteTransaction(partnerId));
			clearSessionCookie(request);
			request.put("loggedIn", false);
			message(request, 200, "Ihr Profil wurde gelöscht.");
			return;
		}

		String message = null;
		String error = null;
		if ("save".equals(action)) {
			error = Backend.execute(new PartnerUpdateTransaction(partnerId, readForm(request)));
			if (error == null) {
				message = "Ihre Angaben wurden gespeichert.";
			}
		}
		showProfile(request, partnerId, message, error);
	}

	private static void showProfile(ThymeRequest request, Object partnerId, String message, String error) {
		DancePartner partner = Backend.read(DancePartner.class, partnerId);
		if (partner == null) {
			message(request, 200, "Profil nicht gefunden.");
			return;
		}
		// Session wurde in dieser Anfrage gesetzt und ist noch nicht lesbar
		request.put("loggedIn", true);
		putFields(request, partner);
		request.put("message", message);
		request.put("error", error);
		request.sendResponse("partner_profile.html");
	}

	// Meine Anlässe

	private static void events(ThymeRequest request, String action) {
		Object partnerId = requireLogin(request);
		if (partnerId == null) {
			return;
		}
		String message = null;
		String error = null;
		if ("add".equals(action)) {
			DancePartnerEventType type = enumValue(DancePartnerEventType.class, request.getParameter("type"));
			if (type == null) {
				error = "Bitte wählen Sie, ob Sie jemanden suchen oder dabei sind.";
			} else {
				error = Backend.execute(new PartnerEventTransaction(partnerId, emptyToNull(request.getParameter("eventId")), type));
			}
			if (error == null) {
				message = "Der Anlass wurde eingetragen.";
			}
		} else if ("remove".equals(action)) {
			error = Backend.execute(new PartnerEventTransaction(partnerId, emptyToNull(request.getParameter("eventId")), null));
			if (error == null) {
				message = "Der Anlass wurde entfernt.";
			}
		}
		showEvents(request, partnerId, message, error);
	}

	private static void showEvents(ThymeRequest request, Object partnerId, String message, String error) {
		DancePartner partner = Backend.read(DancePartner.class, partnerId);
		if (partner == null) {
			message(request, 200, "Profil nicht gefunden.");
			return;
		}
		// Session wurde eventuell in dieser Anfrage gesetzt und ist noch nicht lesbar
		request.put("loggedIn", true);
		List<DancePartnerEvent> myEvents = myEvents(partner);
		request.put("myEvents", myEventViews(myEvents));
		request.put("eventOptions", eventOptions(myEvents));
		request.put("message", message);
		request.put("error", error);
		request.sendResponse("partner_events.html");
	}

	// Nachrichten

	private static final DateTimeFormatter dateTimeFormat = DateTimeFormatter.ofPattern("d.M.yyyy HH:mm");

	private static void inbox(ThymeRequest request, String info) {
		Object me = requireLogin(request);
		if (me == null) {
			return;
		}
		showInbox(request, me, info);
	}

	private static void showInbox(ThymeRequest request, Object me, String info) {
		// Session wurde eventuell in dieser Anfrage gesetzt und ist noch nicht lesbar
		request.put("loggedIn", true);
		List<MessageView> received = new ArrayList<>();
		List<MessageView> sent = new ArrayList<>();
		for (DancePartnerMessage message : messagesOf(me)) {
			MessageView view = messageView(message, me);
			if (view.outgoing) {
				sent.add(view);
			} else {
				received.add(view);
			}
		}
		request.put("received", received);
		request.put("sent", sent);
		request.put("info", info);
		request.sendResponse("partner_inbox.html");
	}

	private static void compose(ThymeRequest request, String action) {
		Object me = requireLogin(request);
		if (me == null) {
			return;
		}
		String to = request.getParameter("to");
		if ("send".equals(action)) {
			String subject = trim(request.getParameter("subject"));
			String text = trim(request.getParameter("text"));
			String error = Backend.execute(new SendDancePartnerMessageTransaction(me, to, subject, text, null, baseUrl()));
			if (error == null) {
				inbox(request, "Nachricht gesendet.");
			} else {
				showCompose(request, to, subject, text, error);
			}
			return;
		}
		showCompose(request, to, "", "", null);
	}

	private static void showCompose(ThymeRequest request, String to, String subject, String text, String error) {
		DancePartner recipient = to == null ? null : Backend.read(DancePartner.class, to);
		if (recipient == null || recipient.lastVerified == null) {
			message(request, 200, "Empfänger nicht gefunden.");
			return;
		}
		request.put("to", to);
		request.put("recipientName", name(recipient));
		request.put("subject", subject);
		request.put("text", text);
		request.put("error", error);
		request.sendResponse("partner_compose.html");
	}

	private static void thread(ThymeRequest request, String action) {
		Object me = requireLogin(request);
		if (me == null) {
			return;
		}
		String id = request.getParameter("id");
		DancePartnerMessage message = id == null ? null : Backend.read(DancePartnerMessage.class, id);
		if (message == null || !(sameId(message.sender, me) || sameId(message.recipient, me))) {
			message(request, 200, "Nachricht nicht gefunden.");
			return;
		}
		String error = null;
		if ("reply".equals(action)) {
			Object otherId = sameId(message.sender, me) ? message.recipient.id : message.sender.id;
			String subject = message.subject.startsWith("Re: ") ? message.subject : "Re: " + message.subject;
			error = Backend.execute(new SendDancePartnerMessageTransaction(me, otherId, subject, request.getParameter("text"), message.id, baseUrl()));
			if (error == null) {
				// nach dem Antworten direkt zurück zu den Nachrichten.
				// TODO: besser mit Weiterleitung (303 auf /partner/messages), damit Neu laden die Antwort nicht nochmals
				// sendet. ThymeRequest kann (noch) nicht umleiten, dafür bräuchte es ThymeRequest.sendRedirect in
				// Minimal-J (ext/thymeleaf). Alternative ohne Framework: history.replaceState im Browser.
				request.put("menuPath", "/partner/messages");
				showInbox(request, me, "Antwort gesendet.");
				return;
			}
		}
		Backend.execute(new MarkDancePartnerMessageReadTransaction(message.id, me));
		request.put("thread", messageView(message, me));
		request.put("error", error);
		request.sendResponse("partner_thread.html");
	}

	private static Object requireLogin(ThymeRequest request) {
		Object me = currentPartnerId(request);
		if (me == null) {
			message(request, 200, "Bitte melden Sie sich zuerst an.");
		}
		return me;
	}

	private static List<DancePartnerMessage> messagesOf(Object partnerId) {
		List<DancePartnerMessage> result = new ArrayList<>();
		for (DancePartnerMessage message : Backend.find(DancePartnerMessage.class, By.ALL.order(DancePartnerMessage.$.createDate))) {
			if (sameId(message.sender, partnerId) || sameId(message.recipient, partnerId)) {
				result.add(message);
			}
		}
		Collections.reverse(result);
		return result;
	}

	private static MessageView messageView(DancePartnerMessage message, Object me) {
		MessageView view = new MessageView();
		view.id = String.valueOf(message.id);
		view.subject = message.subject;
		view.text = message.text;
		view.date = dateTimeFormat.format(message.createDate);
		view.outgoing = sameId(message.sender, me);
		view.from = name(message.sender);
		view.to = name(message.recipient);
		view.unread = !view.outgoing && message.readDate == null;
		if (message.replyTo != null) {
			DancePartnerMessage original = Backend.read(DancePartnerMessage.class, message.replyTo.id);
			if (original != null) {
				view.replyToId = String.valueOf(original.id);
				view.replyToSubject = original.subject;
			}
		}
		return view;
	}

	private static boolean sameId(DancePartner partner, Object id) {
		return partner != null && id != null && String.valueOf(partner.id).equals(String.valueOf(id));
	}

	private static String name(DancePartner partner) {
		return partner == null || partner.name == null ? "gelöschter Tänzer" : partner.name;
	}

	public static class MessageView {
		public String id, subject, text, date, from, to, replyToId, replyToSubject;
		public boolean unread, outgoing;
	}

	// Hilfsmethoden

	private static void message(ThymeRequest request, int statusCode, String text) {
		request.put("message", text);
		request.sendResponse(statusCode, "partner_message.html");
	}

	public static boolean isLoggedIn(ThymeRequest request) {
		return currentPartnerId(request) != null;
	}

	private static Object currentPartnerId(ThymeRequest request) {
		return PartnerAuth.instance.getSessionPartnerId(request.getCookies().get(PartnerAuth.SESSION_COOKIE));
	}

	/**
	 * @param remember true: Cookie bleibt 90 Tage auf dem Gerät. false: Cookie gilt nur für die Browser-Sitzung.
	 */
	private static void setSessionCookie(ThymeRequest request, String token, boolean remember) {
		CookieAttributes attributes = sessionCookieAttributes();
		if (remember) {
			attributes.expires = CookieExpiration.days((int) PartnerAuth.REMEMBER_VALID.toDays());
		}
		request.getCookies().set(PartnerAuth.SESSION_COOKIE, token, attributes);
	}

	private static void clearSessionCookie(ThymeRequest request) {
		request.getCookies().set(PartnerAuth.SESSION_COOKIE, "", sessionCookieAttributes());
	}

	private static CookieAttributes sessionCookieAttributes() {
		CookieAttributes attributes = CookieAttributes.empty();
		attributes.httpOnly = true;
		attributes.secure = baseUrl().startsWith("https");
		attributes.sameSite = "strict";
		attributes.path = "/";
		return attributes;
	}

	private static String baseUrl() {
		String url = Configuration.get("partner.baseUrl", "http://localhost:8080");
		return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
	}

	private static String trim(String value) {
		return value == null ? "" : value.trim();
	}

	/**
	 * Liest die Formulardaten. Validierung erfolgt in den Transactions.
	 */
	private static DancePartner readForm(ThymeRequest request) {
		DancePartner partner = new DancePartner();
		partner.name = trim(request.getParameter("name"));
		partner.email = trim(request.getParameter("email"));
		partner.country = StringUtils.isEmpty(request.getParameter("country")) ? null : request.getParameter("country");
		partner.zip = StringUtils.isEmpty(request.getParameter("zip")) ? null : request.getParameter("zip").trim();
		partner.gender = enumValue(DancePartnerGender.class, request.getParameter("gender"));
		partner.levelDisco = enumValue(DancePartnerLevel.class, request.getParameter("levelDisco"));
		partner.levelStandard = enumValue(DancePartnerLevel.class, request.getParameter("levelStandard"));
		partner.levelSalsa = enumValue(DancePartnerLevel.class, request.getParameter("levelSalsa"));
		partner.levelTango = enumValue(DancePartnerLevel.class, request.getParameter("levelTango"));
		partner.levelWcs = enumValue(DancePartnerLevel.class, request.getParameter("levelWcs"));
		partner.levelKizomba = enumValue(DancePartnerLevel.class, request.getParameter("levelKizomba"));
		partner.leader = request.getParameter("leader") != null;
		partner.follower = request.getParameter("follower") != null;
		partner.sendNotifications = request.getParameter("sendNotifications") != null;
		partner.birthYear = integerValue(request.getParameter("birthYear"));
		partner.interests.addAll(enumValues(DancePartnerInterest.class, request.getParameters().get("interest")));
		return partner;
	}

	private static String emptyToNull(String value) {
		return StringUtils.isEmpty(value) ? null : value;
	}

	/**
	 * @return eingetragene Anlässe, die noch nicht vorbei sind, nach Datum sortiert
	 */
	private static List<DancePartnerEvent> myEvents(DancePartner partner) {
		LocalDate today = LocalDate.now();
		List<DancePartnerEvent> events = new ArrayList<>();
		for (DancePartnerEvent event : partner.events) {
			if (event.danceEvent != null && event.type != null && !event.danceEvent.date.isBefore(today)) {
				events.add(event);
			}
		}
		events.sort(Comparator.comparing((DancePartnerEvent event) -> event.danceEvent.date).thenComparing(event -> event.danceEvent.from, Comparator.nullsLast(Comparator.naturalOrder())));
		return events;
	}

	private static List<MyEventView> myEventViews(List<DancePartnerEvent> events) {
		List<MyEventView> views = new ArrayList<>();
		for (DancePartnerEvent event : events) {
			MyEventView view = new MyEventView();
			view.id = String.valueOf(event.danceEvent.id);
			view.label = eventLabel(event.danceEvent);
			view.type = event.type == DancePartnerEventType.searchPartner ? "suche Partner" : "bin dabei";
			views.add(view);
		}
		return views;
	}

	/**
	 * @return kommende Anlässe, die noch nicht eingetragen sind
	 */
	private static List<Option> eventOptions(List<DancePartnerEvent> myEvents) {
		Set<String> taken = new HashSet<>();
		for (DancePartnerEvent event : myEvents) {
			taken.add(String.valueOf(event.danceEvent.id));
		}
		List<Option> options = new ArrayList<>();
		for (DanceEvent event : Backend.find(DanceEvent.class, FlotteSohleRepository.EventsQuery.instance)) {
			String id = String.valueOf(event.id);
			if (!taken.contains(id)) {
				options.add(new Option(id, eventLabel(event), false));
			}
		}
		return options;
	}

	private static String eventLabel(DanceEvent event) {
		String location = event.location != null ? event.location.name : "";
		return event.getDayOfWeek() + ", " + dateFormat.format(event.date) + " " + event.from + " " + location;
	}

	private static <E extends Enum<E>> E enumValue(Class<E> type, String value) {
		if (StringUtils.isEmpty(value)) {
			return null;
		}
		try {
			return Enum.valueOf(type, value);
		} catch (IllegalArgumentException x) {
			return null;
		}
	}

	private static <E extends Enum<E>> List<E> enumValues(Class<E> type, Collection<String> values) {
		List<E> result = new ArrayList<>();
		if (values != null) {
			for (String value : values) {
				E enumValue = enumValue(type, value);
				if (enumValue != null) {
					result.add(enumValue);
				}
			}
		}
		return result;
	}

	private static Integer integerValue(String value) {
		try {
			return Integer.valueOf(value.trim());
		} catch (RuntimeException x) {
			return null;
		}
	}

	// Auswahllisten

	public static class Option {
		public String value, label;
		public boolean selected;

		Option(String value, String label, boolean selected) {
			this.value = value;
			this.label = label;
			this.selected = selected;
		}
	}

	private static List<Option> genderOptions(DancePartnerGender selected) {
		List<Option> options = new ArrayList<>();
		for (DancePartnerGender gender : DancePartnerGender.values()) {
			options.add(new Option(gender.name(), gender == DancePartnerGender.male ? "Mann" : "Frau", gender == selected));
		}
		return options;
	}

	private static List<Option> countryOptions(String selected) {
		List<Option> options = new ArrayList<>();
		for (String country : DancePartner.COUNTRIES) {
			options.add(new Option(country, country, country.equals(selected)));
		}
		return options;
	}

	/**
	 * Optional: die erste Option ist leer (kein Niveau angegeben).
	 */
	private static List<Option> levelOptions(DancePartnerLevel selected) {
		List<Option> options = new ArrayList<>();
		options.add(new Option("", "–", selected == null));
		for (DancePartnerLevel level : DancePartnerLevel.values()) {
			options.add(new Option(level.name(), levelLabel(level), level == selected));
		}
		return options;
	}

	private static String levelLabel(DancePartnerLevel level) {
		return switch (level) {
		case beginner -> "Anfänger";
		case intermediate -> "Mittel";
		case good -> "Gut";
		case veryGood -> "Sehr gut";
		};
	}

	private static List<Option> interestOptions(Collection<DancePartnerInterest> selected) {
		List<Option> options = new ArrayList<>();
		for (DancePartnerInterest interest : DancePartnerInterest.values()) {
			options.add(new Option(interest.name(), interestLabel(interest), selected != null && selected.contains(interest)));
		}
		return options;
	}

	private static String interestLabel(DancePartnerInterest interest) {
		return switch (interest) {
		case events -> "Anlässe";
		case courses -> "Kurse";
		case balls -> "Bälle";
		case competition -> "Turniertanz";
		};
	}

	// Anzeige

	/**
	 * Öffentliche Sicht auf einen Tanzpartner. Enthält bewusst keine Kontaktdaten.
	 */
	public static class PartnerView {
		public String id, name;
		/** Für die Liste: z.B. "Tänzer für Anlässe, Turniertanz aus 8645 mit Jahrgang 1974." */
		public String description;
		/** Für die Liste, dritte Zeile: z.B. "Disco Swing: Sehr gut, Salsa / Bachata: Anfänger", leer wenn kein Niveau */
		public String levels;
		/** Für die Seite eines Anlasses, ohne Jahrgang: z.B. "Gute Tänzerin, auch als Leader" */
		public String shortDescription;
		/** Für die Liste: "Ich suche ... für ..." bzw. "Ich bin anwesend am ...", leer wenn keine kommenden Anlässe */
		public String searching, attending;

		static PartnerView of(DancePartner partner) {
			PartnerView view = new PartnerView();
			view.id = String.valueOf(partner.id);
			view.name = partner.name;
			view.description = description(partner);
			view.levels = levelText(partner);
			view.shortDescription = shortDescription(partner);
			view.searching = eventSentence(partner, DancePartnerEventType.searchPartner);
			view.attending = eventSentence(partner, DancePartnerEventType.beThere);
			return view;
		}

		/**
		 * @return z.B. "Tänzer für Anlässe, Turniertanz aus 8645 mit Jahrgang 1974, auch als Leader." Nur vorhandene Angaben.
		 */
		private static String description(DancePartner partner) {
			boolean female = partner.gender == DancePartnerGender.female;
			StringBuilder s = new StringBuilder(genderDescription(female));
			String interests = interestText(partner);
			if (!interests.isEmpty()) {
				s.append(" für ").append(interests);
			}
			if (partner.zip != null && !partner.zip.isBlank()) {
				s.append(" aus ").append(partner.zip);
			}
			if (partner.birthYear != null) {
				s.append(" mit Jahrgang ").append(partner.birthYear);
			}
			return s.append(roleSuffix(partner)).append('.').toString();
		}

		/**
		 * @return z.B. "Disco Swing: Sehr gut, Salsa / Bachata: Anfänger", leer wenn kein Niveau angegeben ist
		 */
		private static String levelText(DancePartner partner) {
			List<String> entries = new ArrayList<>();
			addLevel(entries, "Disco Swing", partner.levelDisco);
			addLevel(entries, "Standard / Latin", partner.levelStandard);
			addLevel(entries, "Salsa / Bachata", partner.levelSalsa);
			addLevel(entries, "Tango Argentino", partner.levelTango);
			addLevel(entries, "West Coast Swing", partner.levelWcs);
			addLevel(entries, "Kizomba", partner.levelKizomba);
			return String.join(", ", entries);
		}

		private static void addLevel(List<String> entries, String style, DancePartnerLevel level) {
			if (level != null) {
				entries.add(style + ": " + levelLabel(level));
			}
		}

		private static String interestText(DancePartner partner) {
			StringBuilder interestText = new StringBuilder();
			for (DancePartnerInterest interest : partner.interests) {
				if (interestText.length() > 0) {
					interestText.append(", ");
				}
				interestText.append(interestLabel(interest));
			}
			return interestText.toString();
		}

		private static String shortDescription(DancePartner partner) {
			boolean female = partner.gender == DancePartnerGender.female;
			return genderDescription(female) + roleSuffix(partner);
		}

		/**
		 * Erwähnt wird nur, was vom Üblichen (Mann führt, Frau folgt) abweicht.
		 */
		private static String roleSuffix(DancePartner partner) {
			boolean female = partner.gender == DancePartnerGender.female;
			boolean leader = Boolean.TRUE.equals(partner.leader);
			boolean follower = Boolean.TRUE.equals(partner.follower);
			if (female && leader) {
				return follower ? ", auch als Leader" : ", nur als Leader";
			} else if (!female && follower) {
				return leader ? ", auch als Follower" : ", nur als Follower";
			}
			return "";
		}

		/**
		 * Das Niveau wird in der Übersicht bewusst nicht angezeigt, es ist pro Tanzstil angegeben.
		 */
		private static String genderDescription(boolean female) {
			return female ? "Tänzerin" : "Tänzer";
		}

		/**
		 * @return z.B. "Ich suche einen Tanzpartner für Sa 5.12. Demo Saal und So 6.12. Demo Bar", leer wenn keine
		 *         kommenden Anlässe dieses Typs eingetragen sind
		 */
		private static String eventSentence(DancePartner partner, DancePartnerEventType type) {
			List<DancePartnerEvent> events = new ArrayList<>();
			for (DancePartnerEvent event : myEvents(partner)) {
				if (event.type == type) {
					events.add(event);
				}
			}
			if (events.isEmpty()) {
				return "";
			}
			StringBuilder s = new StringBuilder();
			if (type == DancePartnerEventType.searchPartner) {
				s.append(partner.gender == DancePartnerGender.female ? "Ich suche einen Tanzpartner für " : "Ich suche eine Tanzpartnerin für ");
			} else {
				s.append("Ich bin anwesend am ");
			}
			for (int i = 0; i < events.size(); i++) {
				if (i > 0) {
					s.append(i == events.size() - 1 ? " und " : ", ");
				}
				s.append(shortEventLabel(events.get(i).danceEvent));
			}
			return s.toString();
		}

		private static String shortEventLabel(DanceEvent event) {
			String location = event.location != null ? " " + event.location.name : "";
			return event.getDayOfWeek().substring(0, 2) + " " + shortDateFormat.format(event.date) + location;
		}
	}

	public static class MyEventView {
		public String id, label, type;
	}
}
