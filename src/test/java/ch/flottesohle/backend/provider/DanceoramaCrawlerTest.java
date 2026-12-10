package ch.flottesohle.backend.provider;

import java.io.IOException;
import java.io.InputStream;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.minimalj.application.Application;

import ch.flottesohle.FlotteSohle;
import ch.flottesohle.backend.provider.DanceoramaCrawler;

public class DanceoramaCrawlerTest {

	@BeforeAll
	public static void setupRepository() {
		Application.setInstance(new FlotteSohle());
	}

	@AfterAll
	public static void afterClass() {
		TestUtil.shutdown();
	}
	
	@Test
	@Disabled
	public void test() throws IOException {
		DanceoramaCrawler crawler = new DanceoramaCrawler();
		InputStream s = getClass().getResourceAsStream("danceorama.html");
		Document doc = Jsoup.parse(s, "UTF-8", DanceoramaCrawler.AGENDA_URL);
		crawler.updateEvents(doc);
	}
}
