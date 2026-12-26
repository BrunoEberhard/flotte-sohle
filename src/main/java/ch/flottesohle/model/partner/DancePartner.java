package ch.flottesohle.model.partner;

import java.time.LocalDateTime;
import java.time.Year;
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
	
	public enum DancePartnerGender {
		male, female;
	}

	@NotEmpty
	@Size(50)
	public String name;

	@NotEmpty
	public DancePartnerGender gender;

	@NotEmpty
	public Boolean leader, follower;

	@Comment("Ländercode. Zur Auswahl stehen die Werte in COUNTRIES.")
	public static final List<String> COUNTRIES = List.of("CH", "DE", "LI", "AT");

	@NotEmpty
	@Size(2)
	public String country = "CH";
	
	@Size(5)
	@Comment("Postleitzahl, nur Ziffern, höchstens 5. Als Text gespeichert, damit führende Nullen (z.B. 01067) erhalten bleiben.")
	public String zip;
	
	@NotEmpty
	@Size(255)
	@Width(Width.SMALLER)
	@Comment("Login-Identität. Nur bestätigte Adressen erscheinen in der Liste bzw. können sich anmelden. Pflicht, da derzeit nur die Registrierung per Email aktiv ist.")
	public String email;
	
	@NotEmpty
	@Comment("Jahrgang")
	public Integer birthYear;

	public enum DancePartnerLevel {
		beginner, intermediate, good, veryGood;
	}
	
	@Comment("Niveau pro Tanzstil. Freiwillig, nicht jeder Tänzer tanzt jeden Stil.")
	public DancePartnerLevel levelDisco, levelStandard, levelSalsa, levelTango, levelWcs, levelKizomba;
	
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
	
	@NotEmpty
	public Boolean sendNotifications = false;
	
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
		events, courses, balls, competition
	}
	
	/**
	 * @return null wenn gültig, sonst eine Fehlermeldung für den Benutzer
	 */
	public String validate() {
		if (name == null || name.isBlank()) {
			return "Bitte geben Sie einen Namen an.";
		}
		if (country == null || !DancePartner.COUNTRIES.contains(country)) {
			return "Bitte wählen Sie ein Land aus.";
		}
		if (zip != null && !zip.matches("\\d{1,5}")) {
			return "Die Postleitzahl darf nur aus höchstens 5 Ziffern bestehen.";
		}
		if (gender == null || leader == null || follower == null) {
			return "Bitte füllen Sie alle Pflichtfelder aus.";
		}
		if (!leader && !follower) {
			return "Bitte wählen Sie mindestens Leader oder Follower.";
		}
		int currentYear = Year.now().getValue();
		if (birthYear == null || birthYear < currentYear - 110 || birthYear > currentYear - 10) {
			return "Bitte geben Sie einen gültigen Jahrgang an.";
		}
		return null;
	}
}
