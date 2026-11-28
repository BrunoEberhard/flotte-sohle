package ch.flottesohle.backend;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

import org.minimalj.backend.Backend;
import org.minimalj.repository.query.By;
import org.minimalj.transaction.Transaction;

import ch.flottesohle.model.DanceEvent;
import ch.flottesohle.model.EventStatus;
import ch.flottesohle.model.Location;
import ch.flottesohle.model.partner.DancePartner;
import ch.flottesohle.model.partner.DancePartner.DancePartnerEvent;
import ch.flottesohle.model.partner.DancePartner.DancePartnerEvent.DancePartnerEventType;
import ch.flottesohle.model.partner.DancePartner.DancePartnerGender;
import ch.flottesohle.model.partner.DancePartner.DancePartnerInterest;
import ch.flottesohle.model.partner.DancePartner.DancePartnerLevel;
import ch.flottesohle.model.partner.DancePartnerMessage;
import ch.flottesohle.model.partner.DancePartnerMessage.DancePartnerMessageRef;

/**
 * Legt Beispieldaten für die Entwicklung an: 5 Tanzpartner, 10 Anlässe und 10 Nachrichten. Nur im Dev-Modus aufrufen.
 * <p>
 * Läuft nur, wenn es noch keinen Demo-Tanzpartner gibt, damit ein Neustart keine Duplikate erzeugt.
 */
public class DemoDataTransaction implements Transaction<Void> {
	private static final long serialVersionUID = 1L;

	private static final Logger LOG = Logger.getLogger(DemoDataTransaction.class.getName());

	static final String DEMO_EMAIL = "demo1@example.com";

	@Override
	public Void execute() {
		if (!Backend.find(DancePartner.class, By.field(DancePartner.$.email, DEMO_EMAIL)).isEmpty()) {
			return null;
		}
		LOG.info("Demo-Daten werden angelegt");
		List<DancePartner> partners = createPartners();
		List<DanceEvent> events = createEvents(createLocations());
		linkPartnersToEvents(partners, events);
		createMessages(partners);
		LOG.info("Demo-Daten angelegt: " + partners.size() + " Tanzpartner, " + events.size() + " Anlässe");
		return null;
	}

	private static List<DancePartner> createPartners() {
		List<DancePartner> partners = new ArrayList<>();
		partners.add(partner("Anna", 1, DancePartnerGender.female, true, false, 1990, DancePartnerLevel.good, "CH", "8001",
				DancePartnerInterest.courses, DancePartnerInterest.balls));
		partners.add(partner("Ben", 2, DancePartnerGender.male, true, true, 1985, DancePartnerLevel.intermediate, "CH", "8400",
				DancePartnerInterest.singleEvents, DancePartnerInterest.regularEvents));
		partners.add(partner("Clara", 3, DancePartnerGender.female, false, true, 1993, DancePartnerLevel.beginner, "DE", "10115",
				DancePartnerInterest.courses));
		partners.add(partner("David", 4, DancePartnerGender.male, true, false, 1979, DancePartnerLevel.veryGood, "AT", "1010",
				DancePartnerInterest.competition, DancePartnerInterest.balls));
		partners.add(partner("Eva", 5, DancePartnerGender.female, false, true, 1988, DancePartnerLevel.good, "CH", "6003",
				DancePartnerInterest.regularEvents));
		return partners;
	}

	private static DancePartner partner(String name, int number, DancePartnerGender gender, boolean leader, boolean follower,
			int birthYear, DancePartnerLevel level, String country, String zip, DancePartnerInterest... interests) {
		DancePartner partner = new DancePartner();
		partner.name = name;
		partner.email = "demo" + number + "@example.com";
		partner.gender = gender;
		partner.leader = leader;
		partner.follower = follower;
		partner.birthYear = birthYear;
		partner.level = level;
		partner.country = country;
		partner.zip = zip;
		partner.lastVerified = LocalDateTime.now();
		for (DancePartnerInterest interest : interests) {
			partner.interests.add(interest);
		}
		partner.id = Backend.insert(partner);
		return partner;
	}

	/**
	 * Bestehende Locations werden wiederverwendet, sonst werden drei Demo-Locations angelegt.
	 */
	private static List<Location> createLocations() {
		List<Location> existing = Backend.find(Location.class, By.ALL);
		if (!existing.isEmpty()) {
			return existing;
		}
		List<Location> locations = new ArrayList<>();
		locations.add(location("Demo Tanzschule", "Bahnhofstrasse 1", "8001 Zürich"));
		locations.add(location("Demo Saal", "Hauptstrasse 12", "8400 Winterthur"));
		locations.add(location("Demo Bar", "Dorfplatz 3", "6003 Luzern"));
		return locations;
	}

	private static Location location(String name, String address, String city) {
		Location location = new Location();
		location.name = name;
		location.address = address;
		location.city = city;
		location.country = "CH";
		location.school = false;
		location.id = Backend.insert(location);
		return location;
	}

	private static List<DanceEvent> createEvents(List<Location> locations) {
		List<DanceEvent> events = new ArrayList<>();
		LocalDate today = LocalDate.now();
		for (int i = 0; i < 10; i++) {
			DanceEvent event = new DanceEvent();
			event.status = EventStatus.generated;
			event.date = today.plusDays(i + 1);
			event.from = LocalTime.of(19 + i % 3, 0);
			event.until = LocalTime.of(1, 0);
			event.location = locations.get(i % locations.size());
			event.line = "Demo-Anlass " + (i + 1);
			event.description = "Beispielanlass für die Entwicklung.";
			event.price = BigDecimal.valueOf(15 + i);
			event.id = Backend.insert(event);
			events.add(event);
		}
		return events;
	}

	/**
	 * Jeder Tanzpartner sucht für zwei Anlässe jemanden oder ist bei einem dabei.
	 */
	private static void linkPartnersToEvents(List<DancePartner> partners, List<DanceEvent> events) {
		for (int i = 0; i < partners.size(); i++) {
			DancePartner partner = partners.get(i);
			DancePartnerEvent searching = new DancePartnerEvent();
			searching.danceEvent = events.get(i * 2);
			searching.type = DancePartnerEventType.searchPartner;
			partner.events.add(searching);

			DancePartnerEvent attending = new DancePartnerEvent();
			attending.danceEvent = events.get(i * 2 + 1);
			attending.type = DancePartnerEventType.beThere;
			partner.events.add(attending);

			Backend.update(partner);
		}
	}

	/**
	 * Zehn Nachrichten: sieben Ursprungsnachrichten und drei Antworten. Einige sind gelesen, andere nicht.
	 */
	private static void createMessages(List<DancePartner> p) {
		DancePartnerMessage m1 = message(p.get(0), p.get(1), "Tanzen am Freitag?", "Hallo Ben, gehst du am Freitag ins Ballroom?", true, null);
		message(p.get(1), p.get(0), "Re: Tanzen am Freitag?", "Klar, ich bin dabei!", false, m1);

		DancePartnerMessage m3 = message(p.get(2), p.get(3), "Workshop-Partner gesucht", "Hast du Lust, am Workshop als Partner mitzumachen?", false, null);
		message(p.get(3), p.get(2), "Re: Workshop-Partner gesucht", "Gerne, ich führe.", false, m3);

		DancePartnerMessage m5 = message(p.get(4), p.get(0), "Salsa?", "Hast du Lust auf einen Salsa-Abend?", true, null);
		message(p.get(0), p.get(4), "Re: Salsa?", "Unbedingt, schreib mir ein Datum.", false, m5);

		message(p.get(1), p.get(4), "Kennst du den Saal?", "Kennst du den Saal in Winterthur schon?", false, null);
		message(p.get(2), p.get(4), "Gemütlicher Abend", "Hast du am Samstag Zeit?", false, null);
		message(p.get(0), p.get(2), "Turniertanz?", "Möchtest du mal einen Turniertanz-Kurs ausprobieren?", false, null);
		message(p.get(4), p.get(3), "Hey David", "Schön, dich in den Demo-Daten zu sehen.", false, null);
	}

	private static DancePartnerMessage message(DancePartner sender, DancePartner recipient, String subject, String text, boolean read,
			DancePartnerMessage replyTo) {
		DancePartnerMessage message = new DancePartnerMessage();
		message.sender = sender;
		message.recipient = recipient;
		message.subject = subject;
		message.text = text;
		message.readDate = read ? LocalDateTime.now() : null;
		if (replyTo != null) {
			DancePartnerMessageRef ref = new DancePartnerMessageRef();
			ref.id = replyTo.id;
			message.replyTo = ref;
		}
		message.id = Backend.insert(message);
		return message;
	}
}
