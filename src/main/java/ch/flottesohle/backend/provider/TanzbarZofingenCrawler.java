package ch.flottesohle.backend.provider;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jsoup.Jsoup;
import org.minimalj.repository.query.By;

import ch.flottesohle.backend.DanceEventProvider;
import ch.flottesohle.backend.EventUpdateCounter;
import ch.flottesohle.model.DanceEvent;
import ch.flottesohle.model.EventStatus;
import ch.flottesohle.model.Location;
import ch.flottesohle.model.Region;

/**
 * Liest die Termine aus dem Wix-Kalender von tan-z.ch. Die Termine stehen als eingebettetes JSON im HTML.
 * Übernommen werden nur Paartanz-Anlässe (z.B. «Standard Paartanz», «Paartanz mit Schlager»).
 */
public class TanzbarZofingenCrawler extends DanceEventProvider {
	private static final long serialVersionUID = 1L;

	private static final String AGENDA_URL = "https://www.tan-z.ch/kalender-veranstalter";
	private static final ZoneId ZONE = ZoneId.of("Europe/Zurich");

	// Im eingebetteten JSON steht der Titel eines Anlasses einige hundert Zeichen nach seinem Zeitplan.
	private static final Pattern EVENT_PATTERN = Pattern.compile(
			"\"startDate\":\"([^\"]+)\",\"endDate\":\"([^\"]+)\".{0,3000}?\"title\":\"([^\"]*)\"",
			Pattern.DOTALL);

	@Override
	public EventUpdateCounter updateEvents() throws IOException {
		EventUpdateCounter result = new EventUpdateCounter();

		String html = Jsoup.connect(AGENDA_URL).userAgent(USER_AGENT).maxBodySize(0).execute().body();
		for (SiteEvent siteEvent : parse(html)) {
			LocalDate date = siteEvent.start().atZone(ZONE).toLocalDate();
			if (date.isBefore(LocalDate.now())) {
				continue;
			}

			Optional<DanceEvent> danceEventOptional = findOne(DanceEvent.class,
					By.field(DanceEvent.$.location, location).and(By.field(DanceEvent.$.date, date)));

			DanceEvent danceEvent = danceEventOptional.orElseGet(() -> new DanceEvent());
			if (danceEvent.status == EventStatus.edited) {
				result.skippedEditedEvents++;
				continue;
			} else if (danceEvent.status == EventStatus.blocked) {
				result.skippedBlockedEvents++;
				continue;
			}

			danceEvent.status = EventStatus.generated;
			danceEvent.date = date;
			danceEvent.location = location;
			danceEvent.line = siteEvent.title();
			danceEvent.from = siteEvent.start().atZone(ZONE).toLocalTime();
			danceEvent.until = siteEvent.end().atZone(ZONE).toLocalTime();
			danceEvent.price = BigDecimal.valueOf(10);

			save(danceEvent, result);
		}

		return result;
	}

	/** Ein Anlass aus dem Kalender der Website (Zeitpunkte in UTC). Nur Paartanz-Anlässe werden zurückgegeben. */
	record SiteEvent(String title, Instant start, Instant end) {
	}

	/** Liest alle Paartanz-Anlässe aus dem HTML. Andere Anlässe (Salsa, Kizomba, Hop, …) werden verworfen. */
	static List<SiteEvent> parse(String html) {
		List<SiteEvent> result = new ArrayList<>();
		Matcher matcher = EVENT_PATTERN.matcher(html);
		while (matcher.find()) {
			String title = matcher.group(3);
			if (!title.contains("Paartanz")) {
				continue;
			}
			result.add(new SiteEvent(title, Instant.parse(matcher.group(1)), Instant.parse(matcher.group(2))));
		}
		return result;
	}

	@Override
	protected Location createLocation() {
		Location location = new Location();
		location.country = "Schweiz";
		location.address = "Untere Brühlstrasse 9";
		location.city = "4800 Zofingen";
		location.name = "Tanzbar Zofingen";
		location.url = "https://tan-z.ch/";
		location.region.add(Region.AG);
		return location;
	}

}
