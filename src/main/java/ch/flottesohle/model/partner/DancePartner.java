package ch.flottesohle.model.partner;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.minimalj.model.Keys;
import org.minimalj.model.annotation.Comment;
import org.minimalj.model.annotation.NotEmpty;
import org.minimalj.model.annotation.Size;
import org.minimalj.model.annotation.TechnicalField;
import org.minimalj.model.annotation.TechnicalField.TechnicalFieldType;
import org.minimalj.model.annotation.Width;

import ch.flottesohle.model.DanceEvent;

@Comment("Tanzpartner")
public class DancePartner {
	public static final DancePartner $ = Keys.of(DancePartner.class);

	public Object id;
	
	public enum RegisteredBy {
		email, phone
	}
	
	public RegisteredBy registeredBy;

	public enum DancePartnerGender {
		male, female;
	}

	@NotEmpty
	@Size(50)
	@Comment("Anzeigename (Vorname oder Pseudonym)")
	public String name;

	@NotEmpty
	public DancePartnerGender gender;

	@NotEmpty
	public Boolean leader, follower;

	@Size(32)
	@Width(Width.SMALLER)
	@Comment("Telefonnummern werden im internationalen Format gespeichert (+41 76 123 45 67) aber im Format des Settings Landes angezeigt. Mehrere Nummer könnten mit Komma separiert eingegeben werden. Muss gesetzt sein wenn registeredBy phone.")
	public String phone;

	@Size(255)
	@Width(Width.SMALLER)
	@Comment("Login-Identität. Genau eine Adresse. Nur bestätigte Adressen erscheinen in der Liste bzw. können sich anmelden. Muss gesetzt sein wenn registeredBy email.")
	public String email;
	
	@NotEmpty
	@Comment("Jahrgang")
	public Integer birthYear;

	public enum DancePartnerLevel {
		beginner, intermediate, good, veryGood;
	}
	
	@NotEmpty
	public DancePartnerLevel level;
	
	@Comment("Wann hat der Tänzer das letzte Mal seine Email oder Telefonnummer bestätigt")
	public LocalDateTime lastVerified;
	
	@TechnicalField(TechnicalFieldType.CREATE_DATE)
	@Size(Size.TIME_WITH_SECONDS)
	@NotEmpty
	public LocalDateTime createDate;

	@TechnicalField(TechnicalFieldType.EDIT_DATE)
	@Size(Size.TIME_WITH_SECONDS)
	@Width(Width.DEFAULT)
	@NotEmpty
	public LocalDateTime lastUpdate;
	
	@Comment("Events, an denen der Tänzer teilnimmt, oder für den er/sie jemanden sucht.")
	public final List<DancePartnerEvent> events = new ArrayList<>();
	
	public static class DancePartnerEvent {
		public DanceEvent danceEvent;
		
		@Comment("Ob er/sie jemanden sucht oder einfach anzeigt, dass er/sie dort sein wird.")
		public enum DancePartnerEventType {
			searchPartner, beThere
		}
		
		public DancePartnerEventType type;
	}
	
	public final Set<DancePartnerInterest> interests = new HashSet<>();
	
	public enum DancePartnerInterest {
		singleEvents, regularEvents, courses, balls, competition
	}
}
