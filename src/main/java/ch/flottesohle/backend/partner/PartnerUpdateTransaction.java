package ch.flottesohle.backend.partner;

import org.minimalj.backend.Backend;
import org.minimalj.transaction.Transaction;

import ch.flottesohle.model.partner.DancePartner;
import ch.flottesohle.model.partner.DancePartner.DancePartnerInterest;

/**
 * Speichert die Angaben eines angemeldeten Tanzpartners. Die E-Mail-Adresse ist nicht änderbar. Anlässe werden mit
 * {@link PartnerEventTransaction} einzeln eingetragen.
 *
 * @param partnerId id des angemeldeten Tanzpartners (aus der Session, nie aus dem Formular)
 * @param data      geänderte Felder (name, gender, leader, follower, country, zip, birthYear, levelDisco, levelStandard,
 *                  levelSalsa, levelTango, levelWcs, levelKizomba, interests,
 *                  sendNotifications)
 */
public record PartnerUpdateTransaction(Object partnerId, DancePartner data) implements Transaction<String> {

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
		partner.levelDisco = data.levelDisco;
		partner.levelStandard = data.levelStandard;
		partner.levelSalsa = data.levelSalsa;
		partner.levelTango = data.levelTango;
		partner.levelWcs = data.levelWcs;
		partner.levelKizomba = data.levelKizomba;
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
