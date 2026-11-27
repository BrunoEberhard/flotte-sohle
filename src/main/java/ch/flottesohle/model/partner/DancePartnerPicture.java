package ch.flottesohle.model.partner;

import java.time.LocalDateTime;

import org.minimalj.model.Keys;
import org.minimalj.model.annotation.NotEmpty;
import org.minimalj.model.annotation.Size;
import org.minimalj.model.annotation.TechnicalField;
import org.minimalj.model.annotation.TechnicalField.TechnicalFieldType;

// noch nicht implementieren!
public class DancePartnerPicture {
	public static final DancePartnerPicture $ = Keys.of(DancePartnerPicture.class);

	public Object id;
	
	@NotEmpty
	public DancePartner dancePartner;
	
	@Size(1000000)
	@NotEmpty
	public byte[] image;
	
	public Boolean approved = false;
	
	@TechnicalField(TechnicalFieldType.CREATE_DATE)
	@Size(Size.TIME_WITH_SECONDS)
	@NotEmpty
	public LocalDateTime createDate;
	
}
