package ch.flottesohle.model.partner;

import java.time.LocalDateTime;

import org.minimalj.model.Keys;
import org.minimalj.model.View;
import org.minimalj.model.annotation.Comment;
import org.minimalj.model.annotation.NotEmpty;
import org.minimalj.model.annotation.Size;
import org.minimalj.model.annotation.TechnicalField;
import org.minimalj.model.annotation.TechnicalField.TechnicalFieldType;

@Comment("Nachricht von einem Tanzpartner an einen anderen. Antworten sind eigene Nachrichten, Betreff mit Re: davor.")
public class DancePartnerMessage {
	public static final DancePartnerMessage $ = Keys.of(DancePartnerMessage.class);

	public Object id;

	@NotEmpty
	public DancePartner sender;

	@NotEmpty
	public DancePartner recipient;

	@NotEmpty
	@Size(100)
	public String subject;

	@NotEmpty
	@Size(2000)
	public String text;

	@Comment("Ursprungsnachricht, wenn diese Nachricht eine Antwort ist")
	public DancePartnerMessageRef replyTo;

	@TechnicalField(TechnicalFieldType.CREATE_DATE)
	@Size(Size.TIME_WITH_SECONDS)
	@NotEmpty
	public LocalDateTime createDate;

	@Comment("Wann der Empfänger die Nachricht geöffnet hat. Leer, solange ungelesen.")
	public LocalDateTime readDate;
	

	public static class DancePartnerMessageRef implements View<DancePartnerMessage> {
		
		public Object id;
		
		public String subject;
	}
}
