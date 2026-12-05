package ch.flottesohle.backend.partner;

import org.minimalj.backend.Backend;
import org.minimalj.transaction.Transaction;

import ch.flottesohle.model.partner.DancePartner;
import ch.flottesohle.model.partner.DancePartner.DancePartnerInterest;

/**
 * Speichert die Angaben eines angemeldeten Tanzpartners. Die E-Mail-Adresse ist nicht änderbar. Anlässe werden mit
 * {@link PartnerEventTransaction} einzeln eingetragen.
 */
public class PartnerUpdateTransaction implements Transaction<String> {
	private static final long serialVersionUID = 1L;

	private final Object partnerId;
	private final DancePartner data;

	/**
	 * @param partnerId id des angemeldeten Tanzpartners (aus der Session, nie aus dem Formular)
	 * @param data      geänderte Felder (name, gender, leader, follower, country, zip, birthYear, level, interests,
	 *                  sendNotifications)
	 */
	public PartnerUpdateTransaction(Object partnerId, DancePartner data) {
		this.partnerId = partnerId;
		this.data = data;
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
		String error = data.validate();
		if (error != null) {
			return error;
		}
		partner.name = data.name.trim();
		partner.gender = data.gender;
		partner.leader = data.leader;
		partner.follower = data.follower;
		partner.country = data.country;
		partner.zip = data.zip;
		partner.birthYear = data.birthYear;
		partner.level = data.level;
		partner.sendNotifications = data.sendNotifications;

		partner.interests.clear();
		if (data.interests != null) {
			for (DancePartnerInterest interest : data.interests) {
				partner.interests.add(interest);
			}
		}

		Backend.update(partner);
		return null;
	}
}
