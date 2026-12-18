package ch.flottesohle.backend.provider;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

public class TanzbarZofingenCrawlerTest {

	private static final String HTML = "{\"scheduling\":{\"config\":{\"startDate\":\"2026-12-15T18:30:00.000Z\",\"endDate\":\"2026-12-15T22:30:00.000Z\","
			+ "\"timeZoneId\":\"Europe\\/Zurich\"},\"formatted\":\"x\"},\"title\":\"Standard Paartanz\",\"description\":\"Discofox\"}"
			+ "{\"scheduling\":{\"config\":{\"startDate\":\"2026-12-16T17:00:00.000Z\",\"endDate\":\"2026-12-16T22:30:00.000Z\"},\"formatted\":\"y\"},"
			+ "\"title\":\"La Bola - Salsa cubana\",\"description\":\"Salsa\"}"
			+ "{\"scheduling\":{\"config\":{\"startDate\":\"2026-12-23T18:30:00.000Z\",\"endDate\":\"2026-12-23T22:30:00.000Z\"},\"formatted\":\"z\"},"
			+ "\"title\":\"Paartanz mit Schlager\",\"description\":\"Schlager\"}";

	@Test
	public void onlyPaartanzEvents() {
		List<TanzbarZofingenCrawler.SiteEvent> events = TanzbarZofingenCrawler.parse(HTML);

		assertEquals(2, events.size());
		assertEquals("Standard Paartanz", events.get(0).title());
		assertEquals(Instant.parse("2026-12-15T18:30:00Z"), events.get(0).start());
		assertEquals(Instant.parse("2026-12-15T22:30:00Z"), events.get(0).end());
		assertEquals("Paartanz mit Schlager", events.get(1).title());
	}

}
