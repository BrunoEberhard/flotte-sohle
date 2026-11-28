package ch.flottesohle.backend.partner;

import java.time.Year;
import java.util.List;
import java.util.logging.Logger;

import org.minimalj.backend.Backend;
import org.minimalj.repository.query.By;
import org.minimalj.transaction.Transaction;

import ch.flottesohle.backend.MailUtil;
import ch.flottesohle.model.partner.DancePartner;

/**
 * Registriert einen Tanzpartner. Die Adresse wird erst nach Klick auf den Bestätigungslink aktiviert.
 * <p>
 * Antwort ist bei gültigen Eingaben immer die gleiche Bestätigung, auch wenn die Adresse schon bestätigt ist. In dem
 * Fall geht eine Mail mit dem Hinweis auf den Login an die Adresse. So lässt sich nicht erraten, welche Adressen
 * registriert sind.
 */
public class PartnerRegisterTransaction implements Transaction<String> {
	private static final long serialVersionUID = 1L;

	private static final Logger LOG = Logger.getLogger(PartnerRegisterTransaction.class.getName());

	private final DancePartner partner;
	private final String baseUrl;

	/**
	 * @param partner Formulardaten (ohne id, lastVerified, Events)
	 * @param baseUrl Adresse der Website, z.B. https://www.flottesohle.ch, für den Bestätigungslink
	 */
	public PartnerRegisterTransaction(DancePartner partner, String baseUrl) {
		this.partner = partner;
		this.baseUrl = baseUrl;
	}

	/**
	 * @return null wenn erfolgreich, sonst eine Fehlermeldung für den Benutzer
	 */
	@Override
	public String execute() {
		String error = validate();
		if (error != null) {
			return error;
		}
		String email = partner.email.trim().toLowerCase();
		partner.email = email;
		partner.name = partner.name.trim();

		List<DancePartner> existing = Backend.find(DancePartner.class, By.field(DancePartner.$.email, email));
		if (!existing.isEmpty()) {
			DancePartner registered = existing.get(0);
			if (registered.lastVerified != null) {
				MailUtil.instance.sendText(email, registered.name, "Flotte Sohle Tanzpartner",
						"Diese Adresse ist bereits für die Tanzpartner-Suche registriert. Bitte melden Sie sich auf der Website an.\n\n" + baseUrl + "/partner/login");
				return null;
			}
			// noch nicht bestätigt: Eintrag durch die neuen Daten ersetzen
			partner.id = registered.id;
			partner.createDate = registered.createDate;
			partner.lastVerified = null;
			Backend.update(partner);
		} else {
			partner.lastVerified = null;
			partner.id = Backend.insert(partner);
		}
		sendConfirmation(partner.id);
		return null;
	}

	private void sendConfirmation(Object partnerId) {
		String token = PartnerAuth.instance.createConfirmation(partnerId);
		String link = baseUrl + "/partner/confirm?token=" + token;
		boolean sent = MailUtil.instance.sendText(partner.email, partner.name, "Flotte Sohle Tanzpartner bestätigen",
				"Hallo " + partner.name + "\n\nBitte bestätigen Sie Ihre E-Mail-Adresse für die Tanzpartner-Suche:\n\n" + link
						+ "\n\nDer Link ist 24 Stunden gültig. Falls Sie sich nicht registriert haben, können Sie diese E-Mail ignorieren.");
		if (!sent) {
			LOG.warning("Bestätigungsmail für Tanzpartner " + partnerId + " konnte nicht gesendet werden");
		}
	}

	private String validate() {
		if (partner.name == null || partner.name.isBlank()) {
			return "Bitte geben Sie einen Namen an.";
		}
		if (partner.email == null || !partner.email.trim().matches("[^\\s,@]+@[^\\s,@]+\\.[^\\s,@]+")) {
			return "Bitte geben Sie genau eine gültige E-Mail-Adresse an.";
		}
		if (partner.country == null || !DancePartner.COUNTRIES.contains(partner.country)) {
			return "Bitte wählen Sie ein Land aus.";
		}
		if (partner.zip != null && !partner.zip.matches("\\d{1,5}")) {
			return "Die Postleitzahl darf nur aus höchstens 5 Ziffern bestehen.";
		}
		if (partner.gender == null || partner.level == null || partner.leader == null || partner.follower == null) {
			return "Bitte füllen Sie alle Pflichtfelder aus.";
		}
		if (!partner.leader && !partner.follower) {
			return "Bitte wählen Sie mindestens Führen oder Folgen.";
		}
		int currentYear = Year.now().getValue();
		if (partner.birthYear == null || partner.birthYear < currentYear - 110 || partner.birthYear > currentYear - 10) {
			return "Bitte geben Sie einen gültigen Jahrgang an.";
		}
		return null;
	}
}
