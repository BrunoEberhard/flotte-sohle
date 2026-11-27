package ch.flottesohle.backend.partner;

import java.time.LocalDateTime;

import org.minimalj.backend.Backend;
import org.minimalj.transaction.Transaction;

import ch.flottesohle.model.partner.DancePartner;

/**
 * Aktiviert einen Tanzpartner nach Klick auf den Bestätigungslink.
 *
 * @return true wenn der Token gültig war und der Tanzpartner bestätigt wurde
 */
public class PartnerConfirmTransaction implements Transaction<Boolean> {
	private static final long serialVersionUID = 1L;

	private final String token;

	public PartnerConfirmTransaction(String token) {
		this.token = token;
	}

	@Override
	public Boolean execute() {
		Object partnerId = PartnerAuth.instance.consumeConfirmation(token);
		if (partnerId == null) {
			return false;
		}
		DancePartner partner = Backend.read(DancePartner.class, partnerId);
		if (partner == null) {
			return false;
		}
		partner.lastVerified = LocalDateTime.now();
		Backend.update(partner);
		return true;
	}
}
