package ch.flottesohle.backend.provider;

import java.io.IOException;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.minimalj.application.Application;

import ch.flottesohle.FlotteSohle;
import ch.flottesohle.backend.provider.Time2DanceCrawler;

public class Time2DanceCrawlerTest {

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
		Time2DanceCrawler crawler = new Time2DanceCrawler();
		crawler.updateEvents();
	}
}
