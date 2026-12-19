package app.recallo.vocabulary.web;

import static app.recallo.identity.IdentityTestSupport.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import app.recallo.TestcontainersConfig;
import app.recallo.identity.AuthUser;
import app.recallo.identity.IdentityTestSupport;
import app.recallo.identity.persistence.UserRepository;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class BulkEntryApiTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	UserRepository users;

	@Autowired
	PasswordEncoder encoder;

	private AuthUser newUser() {
		return IdentityTestSupport.verifiedUser(users, encoder, UUID.randomUUID() + "@gmail.com", "Matkhau123");
	}

	private String json(ResultActions result) throws Exception {
		return result.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
	}

	private String createDeck(AuthUser user) throws Exception {
		ResultActions r = mvc.perform(post("/api/v1/decks").contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\":\"Bulk\"}")
			.with(as(user))).andExpect(status().isCreated());
		return JsonPath.read(json(r), "$.id");
	}

	private ResultActions bulk(AuthUser user, String deckId, String items) throws Exception {
		return mvc.perform(post("/api/v1/entries/bulk").contentType(MediaType.APPLICATION_JSON)
			.content("{\"deckId\":\"" + deckId + "\",\"items\":" + items + "}")
			.with(as(user)));
	}

	private String items(int n) {
		return IntStream.range(0, n)
			.mapToObj(i -> "{\"en\":[\"word" + i + "\"],\"vi\":[\"từ " + i + "\"]}")
			.collect(Collectors.joining(",", "[", "]"));
	}

	private int total(AuthUser user, String deckId) throws Exception {
		return JsonPath.read(json(mvc.perform(get("/api/v1/entries?deckId=" + deckId + "&size=1").with(as(user)))
			.andExpect(status().isOk())), "$.totalItems");
	}

	@Test
	void creates500EntriesAtOnce() throws Exception {
		AuthUser user = newUser();
		String deck = createDeck(user);
		bulk(user, deck, items(500)).andExpect(status().isCreated()).andExpect(jsonPath("$.created").value(500));
		assertThat(total(user, deck)).isEqualTo(500);
	}

	@Test
	void over500OrEmptyReturns400() throws Exception {
		AuthUser user = newUser();
		String deck = createDeck(user);
		bulk(user, deck, items(501)).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.errors[0].field").value("items"))
			.andExpect(jsonPath("$.errors[0].message").value("Mỗi lần thêm tối đa 500 từ"));
		bulk(user, deck, "[]").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("items"))
			.andExpect(jsonPath("$.errors[0].message").value("Cần ít nhất một từ"));
		assertThat(total(user, deck)).isZero();
	}

	@Test
	void oneInvalidItemSavesNothingAndReportsItsIndex() throws Exception {
		AuthUser user = newUser();
		String deck = createDeck(user);
		String items = "[{\"en\":[\"a\"],\"vi\":[\"b\"]},{\"en\":[\"c\"],\"vi\":[\"...\"]},"
				+ "{\"en\":[\"d\"],\"vi\":[\"e\"]},{\"en\":[\"!!\"],\"vi\":[\"f\"]}]";
		bulk(user, deck, items).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.errors.length()").value(2))
			.andExpect(jsonPath("$.errors[0].field").value("items[1].vi"))
			.andExpect(jsonPath("$.errors[1].field").value("items[3].en"));
		assertThat(total(user, deck)).isZero();
	}

	@Test
	void storesNfcFromNfdInput() throws Exception {
		AuthUser user = newUser();
		String deck = createDeck(user);
		String nfd = Normalizer.normalize("quả táo", Normalizer.Form.NFD);
		bulk(user, deck, "[{\"en\":[\"apple\"],\"vi\":[\"" + nfd + "\"]}]").andExpect(status().isCreated());
		String body = json(mvc.perform(get("/api/v1/entries?deckId=" + deck).with(as(user))));
		String stored = JsonPath.read(body, "$.items[0].vi[0]");
		assertThat(stored).isEqualTo(Normalizer.normalize("quả táo", Normalizer.Form.NFC));
	}

	@Test
	void anotherUsersDeckReturns404() throws Exception {
		AuthUser owner = newUser();
		AuthUser other = newUser();
		String deck = createDeck(owner);
		bulk(other, deck, items(2)).andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("DECK_NOT_FOUND"));
		bulk(other, deck, "[]").andExpect(status().isNotFound());
		assertThat(total(owner, deck)).isZero();
	}

}
