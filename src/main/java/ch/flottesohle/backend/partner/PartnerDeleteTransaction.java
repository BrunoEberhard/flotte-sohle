package ch.flottesohle.backend.partner;

import org.minimalj.backend.Backend;
import org.minimalj.transaction.Transaction;

import ch.flottesohle.model.partner.DancePartner;

/**
 * Löscht das Profil eines Tanzpartners und meldet alle seine Sessions ab.
 */
public class PartnerDeleteTransaction implements Transaction<Void> {
	private static final long serialVersionUID = 1L;

	private final Object partnerId;

	public PartnerDeleteTransaction(Object partnerId) {
		this.partnerId = partnerId;
	}

	@Override
	public Void execute() {
		DancePartner partner = Backend.read(DancePartner.class, partnerId);
		if (partner != null) {
			Backend.delete(partner);
		}
		PartnerAuth.instance.logoutPartner(partnerId);
		return null;
	}
}
