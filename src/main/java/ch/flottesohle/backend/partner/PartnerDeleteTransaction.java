package ch.flottesohle.backend.partner;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.minimalj.backend.Backend;
import org.minimalj.repository.query.By;
import org.minimalj.transaction.Transaction;

import ch.flottesohle.model.partner.DancePartner;
import ch.flottesohle.model.partner.DancePartnerMessage;

/**
 * Löscht das Profil eines Tanzpartners samt seiner Nachrichten und meldet alle seine Sessions ab.
 */
public class PartnerDeleteTransaction implements Transaction<Void> {
	private static final long serialVersionUID = 1L;

	private final Object partnerId;

	public PartnerDeleteTransaction(Object partnerId) {
		this.partnerId = partnerId;
	}

	@Override
	public Void execute() {
		String id = String.valueOf(partnerId);
		List<DancePartnerMessage> all = Backend.find(DancePartnerMessage.class, By.ALL);

		// Nachrichten des Tanzpartners sind zu löschen
		List<DancePartnerMessage> affected = new ArrayList<>();
		for (DancePartnerMessage message : all) {
			if (isPartner(message.sender, id) || isPartner(message.recipient, id)) {
				affected.add(message);
			}
		}

		// Antworten anderer Nachrichten zeigen sonst noch auf die zu löschenden Nachrichten
		Set<String> affectedIds = new HashSet<>();
		for (DancePartnerMessage message : affected) {
			affectedIds.add(String.valueOf(message.id));
		}
		for (DancePartnerMessage message : all) {
			if (message.replyTo != null && affectedIds.contains(String.valueOf(message.replyTo.id))) {
				message.replyTo = null;
				Backend.update(message);
			}
		}
		for (DancePartnerMessage message : affected) {
			Backend.delete(message);
		}

		// Sessions zuerst, sie verweisen auf den Tänzer
		PartnerAuth.instance.logoutPartner(partnerId);
		DancePartner partner = Backend.read(DancePartner.class, partnerId);
		if (partner != null) {
			Backend.delete(partner);
		}
		return null;
	}

	private static boolean isPartner(DancePartner partner, String id) {
		return partner != null && id.equals(String.valueOf(partner.id));
	}
}
