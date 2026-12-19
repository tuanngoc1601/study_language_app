package app.recallo.vocabulary.web;

import static app.recallo.identity.IdentityTestSupport.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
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

import app.recallo.TestcontainersConfig;
import app.recallo.identity.AuthUser;
import app.recallo.identity.IdentityTestSupport;
import app.recallo.identity.persistence.UserRepository;
import app.recallo.vocabulary.domain.Deck;
import app.recallo.vocabulary.domain.Entry;
import app.recallo.vocabulary.persistence.DeckRepository;
import app.recallo.vocabulary.persistence.EntryRepository;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class DeckApiTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	UserRepository users;

	@Autowired
	PasswordEncoder encoder;

	@Autowired
	DeckRepository decks;

	@Autowired
	EntryRepository entries;

	private AuthUser newUser() {
		return IdentityTestSupport.verifiedUser(users, encoder, UUID.randomUUID() + "@gmail.com", "Matkhau123");
	}

	private ResultActions send(AuthUser user, org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
			String body) throws Exception {
		if (body != null) {
			request = request.contentType(MediaType.APPLICATION_JSON).content(body);
		}
		return mvc.perform(request.with(as(user)));
	}

	private String createDeck(AuthUser user, String name) throws Exception {
		String body = send(user, post("/api/v1/decks"), "{\"name\":\"" + name + "\",\"description\":\"mô tả\"}")
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
		return com.jayway.jsonpath.JsonPath.read(body, "$.id");
	}

	@Test
	void createsAndListsDecksWithEntryCounts() throws Exception {
		AuthUser user = newUser();
		String first = createDeck(user, "Một");
		createDeck(user, "Hai");
		entries.saveAndFlush(Entry.create(user.id(), UUID.fromString(first), List.of("apple"), List.of("táo"), "", Instant.now()));

		send(user, get("/api/v1/decks"), null).andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(2))
			.andExpect(jsonPath("$[0].name").value("Một"))
			.andExpect(jsonPath("$[0].entryCount").value(1))
			.andExpect(jsonPath("$[0].description").value("mô tả"))
			.andExpect(jsonPath("$[1].name").value("Hai"))
			.andExpect(jsonPath("$[1].entryCount").value(0));
		send(user, get("/api/v1/decks/" + first), null).andExpect(status().isOk())
			.andExpect(jsonPath("$.entryCount").value(1));
	}

	@Test
	void duplicateNameIgnoringCaseReturns409() throws Exception {
		AuthUser user = newUser();
		createDeck(user, "Du lịch");
		send(user, post("/api/v1/decks"), "{\"name\":\"  DU LỊCH \"}").andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("DECK_NAME_TAKEN"))
			.andExpect(jsonPath("$.detail").value("Bạn đã có bộ từ tên này"));
	}

	@Test
	void nfdNameIsTheSameAsNfcName() throws Exception {
		AuthUser user = newUser();
		String nfc = java.text.Normalizer.normalize("Tiếng Anh", java.text.Normalizer.Form.NFC);
		String nfd = java.text.Normalizer.normalize("Tiếng Anh", java.text.Normalizer.Form.NFD);
		String id = createDeck(user, nfc);
		send(user, post("/api/v1/decks"), "{\"name\":\"" + nfd + "\"}").andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("DECK_NAME_TAKEN"));
		String other = createDeck(user, "Khác");
		send(user, patch("/api/v1/decks/" + other), "{\"name\":\"" + nfd + "\"}").andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("DECK_NAME_TAKEN"));
		// 60 ký tự NFC (NFD dài hơn) vẫn hợp lệ, và được lưu dạng NFC.
		String longName = "ệ".repeat(60);
		send(user, patch("/api/v1/decks/" + id),
				"{\"name\":\"" + java.text.Normalizer.normalize(longName, java.text.Normalizer.Form.NFD)
						+ "\",\"description\":\"" + nfd + "\"}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value(longName))
			.andExpect(jsonPath("$.description").value(nfc));
	}

	@Test
	void blankOrTooLongNameReturns400WithFieldError() throws Exception {
		AuthUser user = newUser();
		for (String name : new String[] { "   ", "x".repeat(61) }) {
			send(user, post("/api/v1/decks"), "{\"name\":\"" + name + "\"}").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.errors[0].field").value("name"))
				.andExpect(jsonPath("$.errors[0].message").value("Tên bộ từ cần 1–60 ký tự"));
		}
		send(user, post("/api/v1/decks"), "{}").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("name"));
	}

	@Test
	void descriptionOver300CharsReturns400() throws Exception {
		AuthUser user = newUser();
		send(user, post("/api/v1/decks"), "{\"name\":\"A\",\"description\":\"" + "d".repeat(301) + "\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("description"))
			.andExpect(jsonPath("$.errors[0].message").value("Mô tả tối đa 300 ký tự"));
	}

	@Test
	void updatesNameAndDescription() throws Exception {
		AuthUser user = newUser();
		String id = createDeck(user, "Cũ");
		send(user, patch("/api/v1/decks/" + id), "{\"name\":\" Mới \",\"description\":\"\"}").andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("Mới"))
			.andExpect(jsonPath("$.description").value(""));
		// Chỉ gửi mô tả: giữ nguyên tên.
		send(user, patch("/api/v1/decks/" + id), "{\"description\":\"khác\"}").andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("Mới"))
			.andExpect(jsonPath("$.description").value("khác"));
		send(user, patch("/api/v1/decks/" + id), "{\"name\":\"   \"}").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("name"));
	}

	@Test
	void renameToOtherDecksNameReturns409ButOwnNameIsAllowed() throws Exception {
		AuthUser user = newUser();
		String a = createDeck(user, "Alpha");
		createDeck(user, "Beta");
		send(user, patch("/api/v1/decks/" + a), "{\"name\":\"beta\"}").andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("DECK_NAME_TAKEN"));
		send(user, patch("/api/v1/decks/" + a), "{\"name\":\"ALPHA\"}").andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("ALPHA"));
	}

	@Test
	void deleteRemovesEntriesAndSecondDeleteReturns404() throws Exception {
		AuthUser user = newUser();
		String id = createDeck(user, "Xóa");
		Entry entry = entries.saveAndFlush(
				Entry.create(user.id(), UUID.fromString(id), List.of("apple"), List.of("táo"), "", Instant.now()));

		send(user, delete("/api/v1/decks/" + id), null).andExpect(status().isNoContent());
		assertThat(entries.findById(entry.getId())).isEmpty();
		send(user, delete("/api/v1/decks/" + id), null).andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("DECK_NOT_FOUND"));
	}

	@Test
	void limitsUsersTo200Decks() throws Exception {
		AuthUser user = newUser();
		Instant now = Instant.now();
		for (int i = 0; i < 200; i++) {
			decks.save(Deck.create(user.id(), "Bộ " + i, "", now));
		}
		decks.flush();
		send(user, post("/api/v1/decks"), "{\"name\":\"Thứ 201\"}").andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("DECK_LIMIT_REACHED"))
			.andExpect(jsonPath("$.detail").value("Bạn đã có tối đa 200 bộ từ"));
	}

	@Test
	void otherUserGets404ForMyDeck() throws Exception {
		AuthUser owner = newUser();
		AuthUser other = newUser();
		String id = createDeck(owner, "Riêng tư");

		send(other, get("/api/v1/decks/" + id), null).andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("DECK_NOT_FOUND"));
		send(other, patch("/api/v1/decks/" + id), "{\"name\":\"Chiếm\"}").andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("DECK_NOT_FOUND"));
		send(other, delete("/api/v1/decks/" + id), null).andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("DECK_NOT_FOUND"));
		send(other, get("/api/v1/decks"), null).andExpect(jsonPath("$.length()").value(0));
		send(owner, get("/api/v1/decks/" + id), null).andExpect(status().isOk());
	}

	@Test
	void unauthenticatedRequestReturns401() throws Exception {
		mvc.perform(get("/api/v1/decks")).andExpect(status().isUnauthorized());
	}

}
