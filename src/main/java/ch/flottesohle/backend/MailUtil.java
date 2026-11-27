package ch.flottesohle.backend;

import java.util.Properties;
import java.util.logging.Logger;

import javax.mail.Message;
import javax.mail.PasswordAuthentication;
import javax.mail.Session;
import javax.mail.Transport;
import javax.mail.internet.InternetAddress;
import javax.mail.internet.MimeMessage;

import org.minimalj.application.Configuration;
import org.minimalj.util.StringUtils;

/**
 * Versand von Text-E-Mails für die Tanzpartner-Anmeldung. Angelehnt an lisheane (lish.frontend.util.MailUtil).
 * <p>
 * Konfiguration: mail.smtp.host, mail.smtp.port, mail.smtp.from, mail.smtp.fromName, mail.smtp.user,
 * mail.smtp.password. Ohne Passwort ist kein Versand möglich. Im Dev-Modus werden Mails dann nur ins Log geschrieben,
 * damit Bestätigungs- und Login-Links lokal getestet werden können.
 */
public enum MailUtil {

	instance;

	private static final Logger LOG = Logger.getLogger(MailUtil.class.getName());

	private final String from, fromName;
	private final Session session;

	private MailUtil() {
		Properties properties = new Properties();
		putIfSet(properties, "mail.smtp.host", Configuration.get("mail.smtp.host", null));
		putIfSet(properties, "mail.smtp.port", Configuration.get("mail.smtp.port", null));
		properties.put("mail.smtp.auth", "true");
		properties.put("mail.smtp.starttls.enable", "true");
		from = Configuration.get("mail.smtp.from", null);
		fromName = Configuration.get("mail.smtp.fromName", null);
		String password = Configuration.get("mail.smtp.password", null);
		String user = Configuration.get("mail.smtp.user", from);

		// Properties akzeptieren keine null-Werte. Eine fehlende Konfiguration darf nicht die ganze Klasse zum Absturz bringen.
		if (!StringUtils.isEmpty(password) && !StringUtils.isEmpty(from)) {
			session = Session.getInstance(properties, new javax.mail.Authenticator() {
				@Override
				protected PasswordAuthentication getPasswordAuthentication() {
					return new PasswordAuthentication(user, password);
				}
			});
		} else {
			Logger.getLogger(MailUtil.class.getName()).warning("mail.smtp nicht konfiguriert, Mails werden nur ins Log geschrieben");
			session = null;
		}
	}

	private static void putIfSet(Properties properties, String key, String value) {
		if (!StringUtils.isEmpty(value)) {
			properties.put(key, value);
		}
	}

	public boolean ready() {
		return session != null;
	}

	/**
	 * @param recipient Empfängeradresse
	 * @param name      Anzeigename des Empfängers (darf null sein)
	 * @param subject   Betreff
	 * @param text      Text der E-Mail (UTF-8)
	 * @return false, wenn der Versand fehlgeschlagen ist (Fehler wird geloggt)
	 */
	public boolean sendText(String recipient, String name, String subject, String text) {
		if (!ready()) {
			if (Configuration.isDevModeActive()) {
				LOG.info("Dev-Modus, Mail an " + recipient + " | " + subject + "\n" + text);
				return true;
			}
			LOG.severe("Mail an " + recipient + " nicht versendet: mail.smtp nicht konfiguriert");
			return false;
		}
		try {
			Message msg = new MimeMessage(session);
			msg.setFrom(new InternetAddress(from, fromName));
			msg.setRecipient(Message.RecipientType.TO, new InternetAddress(recipient, name));
			msg.setSubject(subject);
			msg.setContent(text, "text/plain; charset=UTF-8");
			Transport.send(msg);
			return true;
		} catch (Exception e) {
			LOG.severe("Mail an " + recipient + " fehlgeschlagen: " + e.getLocalizedMessage());
			return false;
		}
	}
}
