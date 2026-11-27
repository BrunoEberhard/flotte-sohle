package ch.flottesohle.backend.partner;

import java.time.LocalDateTime;

import org.minimalj.backend.Backend;
import org.minimalj.transaction.Transaction;

import ch.flottesohle.model.partner.DancePartner;

/**
 * Aktiviert einen Tanzpartner nach Klick auf den Bestätigungslink.
 *
 * @return id des bestätigten Tanzpartners, null wenn der Token ungültig oder abgelaufen ist
 */
public class PartnerConfirmTransaction implements Transaction<Object> {
	private static final long serialVersionUID = 1L;

	private final String token;

	public PartnerConfirmTransaction(String token) {
		this.token = token;
	}

	@Override
	public Object execute() {
		Object partnerId = PartnerAuth.instance.consumeConfirmation(token);
		if (partnerId == null) {
			return null;
		}
		DancePartner partner = Backend.read(DancePartner.class, partnerId);
		if (partner == null) {
			return null;
		}
		partner.lastVerified = LocalDateTime.now();
		Backend.update(partner);
		return partnerId;
	}
}
