package ch.flottesohle.model.partner;

import java.time.LocalDateTime;

import org.minimalj.model.Keys;
import org.minimalj.model.annotation.Comment;
import org.minimalj.model.annotation.NotEmpty;
import org.minimalj.model.annotation.Size;
import org.minimalj.model.annotation.TechnicalField;
import org.minimalj.model.annotation.TechnicalField.TechnicalFieldType;

@Comment("Angemeldete Sitzung eines Tanzpartners. Das Token steckt im Cookie partnerSession. Abgelaufene Sitzungen werden beim Zugriff gelöscht.")
public class DancePartnerSession {
	public static final DancePartnerSession $ = Keys.of(DancePartnerSession.class);

	public Object id;

	@NotEmpty
	public DancePartner partner;

	@NotEmpty
	@Size(64)
	public String token;

	@NotEmpty
	public LocalDateTime expires;

	@TechnicalField(TechnicalFieldType.CREATE_DATE)
	@Size(Size.TIME_WITH_SECONDS)
	@NotEmpty
	public LocalDateTime createDate;
}
