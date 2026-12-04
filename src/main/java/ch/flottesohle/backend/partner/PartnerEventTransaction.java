package ch.flottesohle.backend.partner;

import java.time.LocalDate;

import org.minimalj.backend.Backend;
import org.minimalj.transaction.Transaction;

import ch.flottesohle.model.DanceEvent;
import ch.flottesohle.model.partner.DancePartner;
import ch.flottesohle.model.partner.DancePartner.DancePartnerEvent;
import ch.flottesohle.model.partner.DancePartner.DancePartnerEvent.DancePartnerEventType;

/**
 * Trägt einen Anlass beim angemeldeten Tanzpartner ein oder entfernt ihn. Ist der Anlass schon eingetragen, wird nur
 * der Typ ersetzt. Eintragen lassen sich nur Anlässe, die noch nicht vorbei sind.
 */
public class PartnerEventTransaction implements Transaction<String> {
	private static final long serialVersionUID = 1L;

	private final Object partnerId;
	private final Object danceEventId;
	private final DancePartnerEventType type;

	/**
	 * @param partnerId    id des angemeldeten Tanzpartners (aus der Session, nie aus dem Formular)
	 * @param danceEventId id des Anlasses
	 * @param type         suche Partner / bin dabei, null zum Entfernen
	 */
	public PartnerEventTransaction(Object partnerId, Object danceEventId, DancePartnerEventType type) {
		this.partnerId = partnerId;
		this.danceEventId = danceEventId;
		this.type = type;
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
		if (danceEventId == null) {
			return "Bitte wählen Sie einen Anlass aus.";
		}
		String id = String.valueOf(danceEventId);
		partner.events.removeIf(event -> event.danceEvent == null || id.equals(String.valueOf(event.danceEvent.id)));

		if (type != null) {
			DanceEvent danceEvent = Backend.read(DanceEvent.class, danceEventId);
			if (danceEvent == null || danceEvent.date.isBefore(LocalDate.now())) {
				return "Dieser Anlass ist nicht mehr verfügbar.";
			}
			DancePartnerEvent event = new DancePartnerEvent();
			event.danceEvent = danceEvent;
			event.type = type;
			partner.events.add(event);
		}
		Backend.update(partner);
		return null;
	}
}
