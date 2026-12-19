package app.recallo.vocabulary.web;

import static app.recallo.identity.IdentityTestSupport.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import app.recallo.TestcontainersConfig;
import app.recallo.identity.AuthUser;
import app.recallo.identity.IdentityTestSupport;
import app.recallo.identity.persistence.UserRepository;
import app.recallo.vocabulary.persistence.EntryRepository;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class EntryApiTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	UserRepository users;

	@Autowired
	PasswordEncoder encoder;

	@Autowired
	EntryRepository entries;

	private AuthUser newUser() {
		return IdentityTestSupport.verifiedUser(users, encoder, UUID.randomUUID() + "@gmail.com", "Matkhau123");
	}

	private ResultActions send(AuthUser user, MockHttpServletRequestBuilder request, String body) throws Exception {
		if (body != null) {
			request = request.contentType(MediaType.APPLICATION_JSON).content(body);
		}
		return mvc.perform(request.with(as(user)));
	}

	private String json(ResultActions result) throws Exception {
		return result.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
	}

	private String createDeck(AuthUser user, String name) throws Exception {
		return JsonPath.read(json(send(user, post("/api/v1/decks"), "{\"name\":\"" + name + "\"}")
			.andExpect(status().isCreated())), "$.id");
	}

	private ResultActions createEntry(AuthUser user, String deckId, String en, String vi) throws Exception {
		return send(user, post("/api/v1/entries"),
				"{\"deckId\":\"" + deckId + "\",\"en\":" + en + ",\"vi\":" + vi + ",\"note\":\"\"}");
	}

	@Test
	void createEntryCleansAnswersAndStoresNfc() throws Exception {
		AuthUser user = newUser();
		String deck = createDeck(user, "Một");
		String nfd = Normalizer.normalize("quả;táo", Normalizer.Form.NFD);
		createEntry(user, deck, "[\" Big  dog \",\"" + nfd + "\"]", "[\"chó\"]").andExpect(status().isCreated())
			.andExpect(jsonPath("$.en[0]").value("Big dog"))
			.andExpect(jsonPath("$.en[1]").value(Normalizer.normalize("quả,táo", Normalizer.Form.NFC)))
			.andExpect(jsonPath("$.deckId").value(deck))
			.andExpect(jsonPath("$.correctCount").value(0));
	}

	@Test
	void punctuationOnlyAnswerReturns400() throws Exception {
		AuthUser user = newUser();
		String deck = createDeck(user, "Một");
		createEntry(user, deck, "[\"?!\"]", "[\"chó\"]").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.errors[0].field").value("en"))
			.andExpect(jsonPath("$.errors[0].message").value("Cần ít nhất một đáp án tiếng Anh"));
		createEntry(user, deck, "[\"dog\"]", "[]").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("vi"))
			.andExpect(jsonPath("$.errors[0].message").value("Cần ít nhất một nghĩa tiếng Việt"));
	}

	@Test
	void tooManyOrTooLongAnswersReturn400() throws Exception {
		AuthUser user = newUser();
		String deck = createDeck(user, "Một");
		StringBuilder many = new StringBuilder("[");
		for (int i = 0; i < 21; i++) {
			many.append(i > 0 ? "," : "").append("\"w").append(i).append("\"");
		}
		many.append("]");
		createEntry(user, deck, many.toString(), "[\"a\"]").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].message").value("Tối đa 20 đáp án mỗi bên"));
		createEntry(user, deck, "[\"" + "x".repeat(201) + "\"]", "[\"a\"]").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].message").value("Mỗi đáp án tối đa 200 ký tự"));
		send(user, post("/api/v1/entries"), "{\"deckId\":\"" + deck + "\",\"en\":[\"a\"],\"vi\":[\"b\"],\"note\":\""
				+ "n".repeat(1001) + "\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("note"))
			.andExpect(jsonPath("$.errors[0].message").value("Ghi chú tối đa 1000 ký tự"));
	}

	@Test
	void updatesEntryAndMovesItToAnotherDeck() throws Exception {
		AuthUser user = newUser();
		String first = createDeck(user, "Một");
		String second = createDeck(user, "Hai");
		String id = JsonPath.read(json(createEntry(user, first, "[\"dog\"]", "[\"chó\"]")), "$.id");

		send(user, patch("/api/v1/entries/" + id), "{\"en\":[\"puppy\"],\"note\":\"nhỏ\"}").andExpect(status().isOk())
			.andExpect(jsonPath("$.en[0]").value("puppy"))
			.andExpect(jsonPath("$.vi[0]").value("chó"))
			.andExpect(jsonPath("$.note").value("nhỏ"))
			.andExpect(jsonPath("$.deckId").value(first));
		send(user, patch("/api/v1/entries/" + id), "{\"deckId\":\"" + second + "\"}").andExpect(status().isOk())
			.andExpect(jsonPath("$.deckId").value(second));
		send(user, get("/api/v1/entries/" + id), null).andExpect(status().isOk())
			.andExpect(jsonPath("$.deckId").value(second));
		send(user, patch("/api/v1/entries/" + id), "{\"vi\":[\"...\"]}").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("vi"));
	}

	@Test
	void movingToAnotherUsersDeckReturns404() throws Exception {
		AuthUser owner = newUser();
		AuthUser other = newUser();
		String mine = createDeck(owner, "Một");
		String theirs = createDeck(other, "Của họ");
		String id = JsonPath.read(json(createEntry(owner, mine, "[\"dog\"]", "[\"chó\"]")), "$.id");

		send(owner, patch("/api/v1/entries/" + id), "{\"deckId\":\"" + theirs + "\"}").andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("DECK_NOT_FOUND"));
		createEntry(owner, theirs, "[\"dog\"]", "[\"chó\"]").andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("DECK_NOT_FOUND"));
		assertThat(entries.findById(UUID.fromString(id)).orElseThrow().getDeckId()).isEqualTo(UUID.fromString(mine));
	}

	private String restoreBody(String id, String deck, String createdAt) {
		return "{\"id\":\"" + id + "\",\"deckId\":\"" + deck + "\",\"en\":[\"dog\"],\"vi\":[\"chó\"],\"note\":\"\","
				+ "\"correctCount\":3,\"wrongCount\":2,\"createdAt\":\"" + createdAt + "\"}";
	}

	@Test
	void restoreAfterDeleteKeepsIdCountersAndCreatedAt() throws Exception {
		AuthUser user = newUser();
		String deck = createDeck(user, "Một");
		String id = UUID.randomUUID().toString();
		send(user, post("/api/v1/entries/restore"), restoreBody(id, deck, "2026-01-02T03:04:05Z"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.id").value(id))
			.andExpect(jsonPath("$.correctCount").value(3))
			.andExpect(jsonPath("$.wrongCount").value(2))
			.andExpect(jsonPath("$.createdAt").value("2026-01-02T03:04:05Z"));

		send(user, delete("/api/v1/entries/" + id), null).andExpect(status().isNoContent());
		send(user, get("/api/v1/entries/" + id), null).andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("ENTRY_NOT_FOUND"));
		send(user, post("/api/v1/entries/restore"), restoreBody(id, deck, "2026-01-02T03:04:05Z"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.correctCount").value(3));
	}

	@Test
	void restoringTwiceReturns409() throws Exception {
		AuthUser user = newUser();
		AuthUser other = newUser();
		String deck = createDeck(user, "Một");
		String otherDeck = createDeck(other, "Khác");
		String id = UUID.randomUUID().toString();
		send(user, post("/api/v1/entries/restore"), restoreBody(id, deck, "2026-01-02T03:04:05Z"))
			.andExpect(status().isCreated());
		send(user, post("/api/v1/entries/restore"), restoreBody(id, deck, "2026-01-02T03:04:05Z"))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ENTRY_EXISTS"))
			.andExpect(jsonPath("$.detail").value("Từ này đã được khôi phục"));
		// Id của người khác cũng chỉ là 409, không lộ gì thêm.
		send(other, post("/api/v1/entries/restore"), restoreBody(id, otherDeck, "2026-01-02T03:04:05Z"))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ENTRY_EXISTS"));
	}

	@Test
	void restoringIntoDeletedDeckReturns404() throws Exception {
		AuthUser user = newUser();
		String deck = createDeck(user, "Một");
		send(user, delete("/api/v1/decks/" + deck), null).andExpect(status().isNoContent());
		send(user, post("/api/v1/entries/restore"),
				restoreBody(UUID.randomUUID().toString(), deck, "2026-01-02T03:04:05Z"))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("DECK_NOT_FOUND"));
	}

	@Test
	void otherUserGets404ReadingUpdatingOrDeletingMyEntry() throws Exception {
		AuthUser owner = newUser();
		AuthUser other = newUser();
		String deck = createDeck(owner, "Một");
		String id = JsonPath.read(json(createEntry(owner, deck, "[\"dog\"]", "[\"chó\"]")), "$.id");

		send(other, get("/api/v1/entries/" + id), null).andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("ENTRY_NOT_FOUND"));
		send(other, patch("/api/v1/entries/" + id), "{\"note\":\"x\"}").andExpect(status().isNotFound());
		send(other, delete("/api/v1/entries/" + id), null).andExpect(status().isNotFound());
		send(owner, get("/api/v1/entries/" + id), null).andExpect(status().isOk())
			.andExpect(jsonPath("$.note").value(""));
	}

}
