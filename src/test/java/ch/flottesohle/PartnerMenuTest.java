package ch.flottesohle;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.net.ServerSocket;
import java.util.List;
import java.util.stream.Collectors;

import org.htmlunit.WebClient;
import org.htmlunit.html.DomNode;
import org.htmlunit.html.HtmlForm;
import org.htmlunit.html.HtmlPage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.minimalj.frontend.impl.web.WebServer;

import ch.flottesohle.backend.provider.TestUtil;

/**
 * Prüft das Untermenü der Tanzpartner-Seiten: Der Eintrag der Seite, auf der man sich befindet, wird nicht angezeigt.
 * Startet die Anwendung im Dev-Modus (In-Memory-Datenbank mit Demo-Tänzern, Login ohne E-Mail).
 */
public class PartnerMenuTest {

	private static String baseUrl;

	private WebClient webClient;

	@BeforeAll
	public static void startServer() throws IOException {
		int port;
		try (ServerSocket socket = new ServerSocket(0)) {
			port = socket.getLocalPort();
		}
		System.setProperty("MjDevMode", "true");
		System.setProperty("MjFrontendPort", String.valueOf(port));
		WebServer.start(new FlotteSohle());
		baseUrl = "http://localhost:" + port;
	}

	@AfterAll
	public static void stopServer() {
		TestUtil.shutdown();
		System.clearProperty("MjDevMode");
		System.clearProperty("MjFrontendPort");
	}

	@BeforeEach
	public void createWebClient() {
		webClient = new WebClient();
		// die Partner-Seiten funktionieren ohne JavaScript, das Menü wird auf dem Server erzeugt
		webClient.getOptions().setJavaScriptEnabled(false);
		webClient.getOptions().setCssEnabled(false);
	}

	@AfterEach
	public void closeWebClient() {
		webClient.close();
	}

	@Test
	public void listWithoutLogin() throws IOException {
		HtmlPage page = webClient.getPage(baseUrl + "/partner.html");
		assertEquals(List.of("Anmelden"), menu(page));
	}

	@Test
	public void loginPage() throws IOException {
		HtmlPage page = webClient.getPage(baseUrl + "/partner/login");
		assertEquals(List.of(), menu(page));
	}

	@Test
	public void afterLoginInbox() throws IOException {
		HtmlPage page = login();
		assertEquals(List.of("Tanzpartner", "Mein Profil", "Meine Anlässe", "Abmelden"), menu(page));
	}

	@Test
	public void loggedInPages() throws IOException {
		login();
		assertEquals(List.of("Nachrichten", "Mein Profil", "Meine Anlässe", "Abmelden"), menu(webClient.getPage(baseUrl + "/partner.html")));
		assertEquals(List.of("Tanzpartner", "Mein Profil", "Meine Anlässe", "Abmelden"), menu(webClient.getPage(baseUrl + "/partner/messages")));
		assertEquals(List.of("Tanzpartner", "Nachrichten", "Meine Anlässe", "Abmelden"), menu(webClient.getPage(baseUrl + "/partner/profile")));
		assertEquals(List.of("Tanzpartner", "Nachrichten", "Mein Profil", "Abmelden"), menu(webClient.getPage(baseUrl + "/partner/events")));
	}

	/**
	 * Login über das Formular des Dev-Modus mit dem ersten Demo-Tänzer der Auswahl.
	 */
	private HtmlPage login() throws IOException {
		HtmlPage loginPage = webClient.getPage(baseUrl + "/partner/login");
		HtmlForm form = loginPage.getFirstByXPath("//form[input[@name='action' and @value='dev']]");
		return form.getOneHtmlElementByAttribute("button", "type", "submit").click();
	}

	private static List<String> menu(HtmlPage page) {
		return page.querySelectorAll(".partnerMenu a").stream().map(DomNode::getTextContent).map(String::trim).collect(Collectors.toList());
	}
}
