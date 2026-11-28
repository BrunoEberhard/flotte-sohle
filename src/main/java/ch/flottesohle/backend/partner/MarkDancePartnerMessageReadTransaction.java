package ch.flottesohle.backend.partner;

import java.time.LocalDateTime;

import org.minimalj.backend.Backend;
import org.minimalj.transaction.Transaction;

import ch.flottesohle.model.partner.DancePartnerMessage;

/**
 * Markiert eine empfangene Nachricht als gelesen. Wirkt nur, wenn der Tanzpartner tatsächlich der Empfänger ist.
 */
public class MarkDancePartnerMessageReadTransaction implements Transaction<Void> {
	private static final long serialVersionUID = 1L;

	private final Object messageId;
	private final Object partnerId;

	public MarkDancePartnerMessageReadTransaction(Object messageId, Object partnerId) {
		this.messageId = messageId;
		this.partnerId = partnerId;
	}

	@Override
	public Void execute() {
		DancePartnerMessage message = Backend.read(DancePartnerMessage.class, messageId);
		if (message != null && message.readDate == null && message.recipient != null
				&& String.valueOf(message.recipient.id).equals(String.valueOf(partnerId))) {
			message.readDate = LocalDateTime.now();
			Backend.update(message);
		}
		return null;
	}
}
