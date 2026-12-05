package ch.flottesohle.backend.partner;

import java.util.logging.Logger;

import org.minimalj.backend.Backend;
import org.minimalj.transaction.Transaction;

import ch.flottesohle.backend.MailUtil;
import ch.flottesohle.model.partner.DancePartner;
import ch.flottesohle.model.partner.DancePartnerMessage;
import ch.flottesohle.model.partner.DancePartnerMessage.DancePartnerMessageRef;

/**
 * Sendet eine Nachricht von einem angemeldeten Tanzpartner an einen anderen. Empfänger muss bestätigt sein. Hat der
 * Empfänger sendNotifications gesetzt, erhält er eine E-Mail mit Absender und Betreff, nicht aber dem Text.
 *
 * @return null wenn erfolgreich, sonst eine Fehlermeldung
 */
public class SendDancePartnerMessageTransaction implements Transaction<String> {
	private static final long serialVersionUID = 1L;

	private static final Logger LOG = Logger.getLogger(SendDancePartnerMessageTransaction.class.getName());

	private final Object senderId;
	private final Object recipientId;
	private final String subject;
	private final String text;
	private final Object replyToId;
	private final String baseUrl;

	/**
	 * @param replyToId id der Ursprungsnachricht bei einer Antwort, sonst null
	 * @param baseUrl   Adresse der Website, z.B. https://www.flottesohle.ch, für den Link in der Benachrichtigung
	 */
	public SendDancePartnerMessageTransaction(Object senderId, Object recipientId, String subject, String text, Object replyToId, String baseUrl) {
		this.senderId = senderId;
		this.recipientId = recipientId;
		this.subject = subject;
		this.text = text;
		this.replyToId = replyToId;
		this.baseUrl = baseUrl;
	}

	@Override
	public String execute() {
		String cleanSubject = subject == null ? "" : subject.trim();
		String cleanText = text == null ? "" : text.trim();
		if (cleanSubject.isEmpty()) {
			return "Bitte geben Sie einen Betreff an.";
		}
		if (cleanSubject.length() > 100) {
			return "Der Betreff darf höchstens 100 Zeichen lang sein.";
		}
		if (cleanText.isEmpty()) {
			return "Bitte schreiben Sie eine Nachricht.";
		}
		if (cleanText.length() > 2000) {
			return "Die Nachricht darf höchstens 2000 Zeichen lang sein.";
		}
		if (senderId == null || recipientId == null) {
			return "Empfänger nicht gefunden.";
		}
		if (String.valueOf(senderId).equals(String.valueOf(recipientId))) {
			return "Sie können sich nicht selbst schreiben.";
		}

		DancePartner sender = Backend.read(DancePartner.class, senderId);
		DancePartner recipient = Backend.read(DancePartner.class, recipientId);
		if (sender == null) {
			return "Absender nicht gefunden.";
		}
		if (recipient == null || recipient.lastVerified == null) {
			return "Empfänger nicht gefunden.";
		}

		DancePartnerMessage message = new DancePartnerMessage();
		message.sender = sender;
		message.recipient = recipient;
		message.subject = cleanSubject;
		message.text = cleanText;
		if (replyToId != null) {
			DancePartnerMessageRef replyTo = new DancePartnerMessageRef();
			replyTo.id = replyToId;
			message.replyTo = replyTo;
		}
		Backend.insert(message);
		if (Boolean.TRUE.equals(recipient.sendNotifications)) {
			sendNotification(sender, recipient, cleanSubject);
		}
		return null;
	}

	private void sendNotification(DancePartner sender, DancePartner recipient, String subject) {
		boolean sent = MailUtil.instance.sendText(recipient.email, recipient.name, "Flotte Sohle Tanzpartner: Neue Nachricht von " + sender.name,
				"Hallo " + recipient.name + "\n\n" + sender.name + " hat Ihnen eine Nachricht geschickt:\n\nBetreff: " + subject
						+ "\n\nSie können die Nachricht auf der Website lesen und beantworten:\n\n" + baseUrl + "/partner/login"
						+ "\n\nDiese Benachrichtigung können Sie in Ihrem Profil abschalten.");
		if (!sent) {
			// Die Nachricht ist trotzdem gespeichert
			LOG.warning("Benachrichtigung an Tanzpartner " + recipient.id + " konnte nicht gesendet werden");
		}
	}
}
