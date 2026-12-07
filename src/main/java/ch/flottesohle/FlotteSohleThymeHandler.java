package ch.flottesohle;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.minimalj.backend.Backend;
import org.minimalj.frontend.impl.web.Cookies.CookieAttributes;
import org.minimalj.frontend.impl.web.Cookies.CookieExpiration;
import org.minimalj.repository.query.By;
import org.minimalj.repository.query.FieldOperator;
import org.minimalj.thymeleaf.ThymeHttpHandler;
import org.minimalj.thymeleaf.ThymeRequest;
import org.minimalj.util.StringUtils;

import ch.flottesohle.backend.FlotteSohleRepository;
import ch.flottesohle.model.AccessCounter;
import ch.flottesohle.model.DanceEvent;
import ch.flottesohle.model.Location;

public class FlotteSohleThymeHandler extends ThymeHttpHandler {

	private static DateTimeFormatter shortFormat = DateTimeFormatter.ofPattern("d.M.yyyy");

	private static final LocationMapDataProvider locationMapDataProvider = new LocationMapDataProvider();

	/**
	 * Testphase der Partnersuche: Sichtbar ist sie nur für Besucher, die /test.html besucht haben (oder eine Seite der Partnersuche,
	 * z.B. über den Link in einer Mail). Das merkt sich ein Cookie. Sonst sieht die Seite aus wie ohne Partnersuche.
	 */
	private static final String PARTNER_TEST_COOKIE = "partnerTest";

	private static boolean partnerTest(ThymeRequest request) {
		String path = request.getPath();
		boolean partnerTest = request.getCookies().get(PARTNER_TEST_COOKIE) != null;
		if (!partnerTest && (StringUtils.equals(path, "/test.html", "/partner.html") || path.startsWith("/partner/"))) {
			CookieAttributes attributes = CookieAttributes.empty();
			attributes.httpOnly = true;
			attributes.sameSite = "lax";
			attributes.path = "/";
			attributes.expires = CookieExpiration.days(365);
			request.getCookies().set(PARTNER_TEST_COOKIE, "1", attributes);
			partnerTest = true;
		}
		return partnerTest;
	}

	private void showEvents(ThymeRequest request, String template, boolean partnerTest) {
		List<DanceEvent> events = Backend.find(DanceEvent.class, FlotteSohleRepository.EventsQuery.instance);
		request.put("eventsByDay", viewEvents(events));
		putPartnerCounts(request, partnerTest);
		putPartnerHint(request, partnerTest);
		request.sendResponse(template);
	}

	private static void putPartnerCounts(ThymeRequest request, boolean partnerTest) {
		if (partnerTest) {
			PartnerPages.putPartnerCounts(request);
		} else {
			// keine Collections.emptyMap(): Thymeleaf (OGNL) darf deren Methoden nicht aufrufen
			request.put("partnerCounts", new HashMap<String, Integer>());
		}
	}

	/**
	 * Nicht angemeldete Besucher der Testphase sehen im Header den Hinweis auf die Tanzpartner-Suche statt der
	 * Einleitung. Nach dem Ausloggen ist die Session bereits gelöscht, daher hier neu bestimmen.
	 */
	private static void putPartnerHint(ThymeRequest request, boolean partnerTest) {
		request.put("partnerHint", partnerTest && !PartnerPages.isLoggedIn(request));
	}

	@Override
	protected void handle(ThymeRequest request) {
		String path = request.getPath();
		if (StringUtils.equals(path, "/sohle.css")) {
			updateAccessCounter();
		}
		boolean partnerTest = partnerTest(request);
		request.put("partnerTest", partnerTest);

		if (StringUtils.equals(path, "/", "/events.html", "/test.html", "/flyer.html")) {
			showEvents(request, StringUtils.equals(path, "/flyer.html") ? "flyer.html" : "events.html", partnerTest);

		} else if (path.startsWith("/event/")) {
			String id = path.substring("/event/".length());
			DanceEvent event = Backend.read(DanceEvent.class, id);
			request.put("event", event);
			if (event != null) {
				if (partnerTest) {
					PartnerPages.putEventPartners(request, event);
				} else {
					request.put("searchingPartners", new ArrayList<>());
					request.put("attendingPartners", new ArrayList<>());
				}
				request.put("title", event.location.name + " " + shortFormat.format(event.date));
			} else {
				request.put("title", "Anlass nicht gefunden");
			}
			request.sendResponse("event.html");

		} else if (path.startsWith("/eventApplication/")) {
			String id = path.substring("/eventApplication/".length());
			DanceEvent event = Backend.read(DanceEvent.class, id);
			request.put("event", event);
			request.put("isApplication", true);
			request.sendResponse("event.html");
			
		} else if (path.equals("/query")) {
			List<DanceEvent> events = Backend.find(DanceEvent.class,
					By.search(request.getParameter("query")).and(By.field(DanceEvent.$.date, FieldOperator.less, LocalDate.now().plusMonths(1))).order(DanceEvent.$.date));
			request.put("eventsByDay", viewEvents(events));
			putPartnerCounts(request, partnerTest);
			putPartnerHint(request, partnerTest);
			request.sendResponse("events.html");

		} else if (StringUtils.equals(path, "/locations.html")) {
			List<Location> locations = Backend.find(Location.class, By.ALL.order(Location.$.name));
			request.put("locations", locations);
			request.sendResponse(path);

		} else if (StringUtils.equals(path, "/location_map.html")) {
			request.put("locations", locationMapDataProvider.getLocationMapData());
			request.sendResponse(path);
		} else if (StringUtils.equals(path, "/partner.html") || path.startsWith("/partner/")) {
			PartnerPages.handle(request);
			if (!request.isResponseSent()) {
				// z.B. nach dem Ausloggen. ThymeRequest kann nicht umleiten.
				showEvents(request, "events.html", partnerTest);
			}

		} else if (StringUtils.equals(path, "/infos.html")) {
			request.sendResponse(path);
		}
	}

	public Map<String, List<DanceEvent>> viewEvents(List<DanceEvent> events) {
		Map<String, List<DanceEvent>> eventsByDay = new LinkedHashMap<>();
		List<DanceEvent> currentDay = null;
		LocalDate lastDate = null;
		Iterator<DanceEvent> i = events.iterator();
		while (i.hasNext()) {
			DanceEvent event = i.next();
			if (!event.date.equals(lastDate)) {
				currentDay = new ArrayList<>();
				String day = event.getDayOfWeek() + ", " + shortFormat.format(event.date);
				eventsByDay.put(day, currentDay);
				lastDate = event.date;
			}
			currentDay.add(event);
		}
		return eventsByDay;
	}

	private static void updateAccessCounter() {
		LocalDate now = LocalDate.now();
		List<AccessCounter> counterList = Backend.find(AccessCounter.class, By.field(AccessCounter.$.date, now));
		AccessCounter counter;
		if (counterList.isEmpty()) {
			counter = new AccessCounter();
			counter.date = now;
			counter.count = 1;
			Backend.insert(counter);
		} else {
			counter = counterList.get(0);
			counter.count += 1;
			Backend.update(counter);
		}
	}
}
