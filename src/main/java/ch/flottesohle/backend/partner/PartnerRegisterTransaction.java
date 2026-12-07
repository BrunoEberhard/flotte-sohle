package ch.flottesohle.backend.partner;

import java.util.List;
import java.util.logging.Logger;

import org.minimalj.backend.Backend;
import org.minimalj.repository.query.By;
import org.minimalj.transaction.Transaction;

import ch.flottesohle.backend.MailUtil;
import ch.flottesohle.backend.partner.PartnerAuth.RegistrationMailPermission;
import ch.flottesohle.model.partner.DancePartner;

/**
 * Registriert einen Tanzpartner. Die Adresse wird erst nach Klick auf den Bestätigungslink aktiviert.
 * <p>
 * Antwort ist bei gültigen Eingaben immer die gleiche Bestätigung, auch wenn die Adresse schon bestätigt ist. In dem
 * Fall geht eine Mail mit dem Hinweis auf den Login an die Adresse. So lässt sich nicht erraten, welche Adressen
 * registriert sind.
 * <p>
 * Pro Adresse geht höchstens alle 10 Minuten eine Mail raus, über alle Adressen gilt ein Limit pro Stunde (siehe
 * {@link PartnerAuth#requestRegistrationMail(String)}). Ist dieses erreicht, wird auch nichts gespeichert, damit die
 * Datenbank nicht mit unbestätigten Einträgen geflutet werden kann.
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

		RegistrationMailPermission permission = PartnerAuth.instance.requestRegistrationMail(email);
		if (permission == RegistrationMailPermission.LIMIT_REACHED) {
			LOG.warning("Registrierung für " + email + " abgelehnt, zu viele Registrierungen");
			return "Im Moment sind zu viele Registrierungen im Gang. Bitte versuchen Sie es später nochmals.";
		}
		boolean sendMail = permission == RegistrationMailPermission.SEND;

		List<DancePartner> existing = Backend.find(DancePartner.class, By.field(DancePartner.$.email, email));
		if (!existing.isEmpty()) {
			DancePartner registered = existing.get(0);
			if (registered.lastVerified != null) {
				if (!sendMail) {
					return null;
				}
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
		// Bei TOO_SOON sind die Daten aktualisiert, der Link aus der letzten Mail gilt weiterhin
		if (sendMail) {
			sendConfirmation(partner.id);
		}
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
		if (partner.email == null || !partner.email.trim().matches("[^\\s,@]+@[^\\s,@]+\\.[^\\s,@]+")) {
			return "Bitte geben Sie eine gültige E-Mail-Adresse an.";
		}
		return partner.validate();
	}
}
