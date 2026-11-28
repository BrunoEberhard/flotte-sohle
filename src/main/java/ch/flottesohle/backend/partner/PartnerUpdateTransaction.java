package ch.flottesohle.backend.partner;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.minimalj.backend.Backend;
import org.minimalj.transaction.Transaction;

import ch.flottesohle.model.DanceEvent;
import ch.flottesohle.model.partner.DancePartner;
import ch.flottesohle.model.partner.DancePartner.DancePartnerEvent;
import ch.flottesohle.model.partner.DancePartner.DancePartnerInterest;

/**
 * Speichert die Angaben eines angemeldeten Tanzpartners. Die E-Mail-Adresse ist nicht änderbar.
 * <p>
 * Nur Anlässe, die noch nicht vorbei sind, werden übernommen.
 */
public class PartnerUpdateTransaction implements Transaction<String> {
	private static final long serialVersionUID = 1L;

	private final Object partnerId;
	private final DancePartner data;
	private final List<DancePartnerEvent> events;

	/**
	 * @param partnerId id des angemeldeten Tanzpartners (aus der Session, nie aus dem Formular)
	 * @param data      geänderte Felder (name, gender, leader, follower, phone, birthYear, level, interests)
	 * @param events    gewählte Anlässe mit Typ
	 */
	public PartnerUpdateTransaction(Object partnerId, DancePartner data, List<DancePartnerEvent> events) {
		this.partnerId = partnerId;
		this.data = data;
		this.events = events;
	}

	/**
	 * @return null wenn erfolgreich, sonst eine Fehlermeldung
	 */
	@Override
	public String execute() {
		DancePartner partner = Backend.read(DancePartner.class, partnerId);
		if (partner == null) {
			return "Profil nicht gefunden.";
		}
		if (data.name == null || data.name.isBlank()) {
			return "Bitte geben Sie einen Namen an.";
		}
		if (data.country == null || !DancePartner.COUNTRIES.contains(data.country)) {
			return "Bitte wählen Sie ein Land aus.";
		}
		if (data.zip != null && !data.zip.matches("\\d{1,5}")) {
			return "Die Postleitzahl darf nur aus höchstens 5 Ziffern bestehen.";
		}
		if (data.gender == null || data.level == null || data.leader == null || data.follower == null) {
			return "Bitte füllen Sie alle Pflichtfelder aus.";
		}
		if (!data.leader && !data.follower) {
			return "Bitte wählen Sie mindestens Führen oder Folgen.";
		}
		partner.name = data.name.trim();
		partner.gender = data.gender;
		partner.leader = data.leader;
		partner.follower = data.follower;
		partner.phone = data.phone;
		partner.country = data.country;
		partner.zip = data.zip;
		partner.birthYear = data.birthYear;
		partner.level = data.level;

		partner.interests.clear();
		if (data.interests != null) {
			for (DancePartnerInterest interest : data.interests) {
				partner.interests.add(interest);
			}
		}

		List<DancePartnerEvent> validEvents = new ArrayList<>();
		LocalDate today = LocalDate.now();
		for (DancePartnerEvent event : events) {
			DanceEvent danceEvent = event.danceEvent == null ? null : Backend.read(DanceEvent.class, event.danceEvent.id);
			if (danceEvent != null && event.type != null && !danceEvent.date.isBefore(today)) {
				DancePartnerEvent validEvent = new DancePartnerEvent();
				validEvent.danceEvent = danceEvent;
				validEvent.type = event.type;
				validEvents.add(validEvent);
			}
		}
		partner.events.clear();
		partner.events.addAll(validEvents);

		Backend.update(partner);
		return null;
	}
}
