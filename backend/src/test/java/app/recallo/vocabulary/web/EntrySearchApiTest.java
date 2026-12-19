package app.recallo.vocabulary.web;

import static app.recallo.identity.IdentityTestSupport.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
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

import com.jayway.jsonpath.JsonPath;

import app.recallo.TestcontainersConfig;
import app.recallo.identity.AuthUser;
import app.recallo.identity.IdentityTestSupport;
import app.recallo.identity.persistence.UserRepository;
import app.recallo.vocabulary.domain.Entry;
import app.recallo.vocabulary.persistence.EntryRepository;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class EntrySearchApiTest {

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

	private String json(ResultActions result) throws Exception {
		return result.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
	}

	private String createDeck(AuthUser user, String name) throws Exception {
		return JsonPath.read(json(mvc.perform(post("/api/v1/decks").with(as(user))
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\":\"" + name + "\"}")).andExpect(status().isCreated())), "$.id");
	}

	private String createEntry(AuthUser user, String deckId, String en, String vi, String note) throws Exception {
		return JsonPath.read(json(mvc.perform(post("/api/v1/entries").with(as(user))
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"deckId\":\"" + deckId + "\",\"en\":" + en + ",\"vi\":" + vi + ",\"note\":\"" + note + "\"}"))
			.andExpect(status().isCreated())), "$.id");
	}

	private ResultActions list(AuthUser user, String query) throws Exception {
		return mvc.perform(get(java.net.URI.create("/api/v1/entries" + query)).with(as(user)));
	}

	private ResultActions duplicates(AuthUser user, String body) throws Exception {
		return mvc.perform(post("/api/v1/entries/duplicates").with(as(user))
			.contentType(MediaType.APPLICATION_JSON)
			.content(body));
	}

	@Test
	void searchIgnoresDiacriticsAndCase() throws Exception {
		AuthUser user = newUser();
		String deck = createDeck(user, "Một");
		createEntry(user, deck, "[\"apple\"]", "[\"quả táo\"]", "");
		createEntry(user, deck, "[\"dog\"]", "[\"chó\"]", "");
		for (String q : List.of("qua%20tao", "T%C3%81O", "t%C3%A1o")) {
			list(user, "?q=" + q).andExpect(status().isOk())
				.andExpect(jsonPath("$.totalItems").value(1))
				.andExpect(jsonPath("$.items[0].en[0]").value("apple"));
		}
	}

	@Test
	void searchCollapsesWhitespaceAndStraightensApostrophes() throws Exception {
		AuthUser user = newUser();
		String deck = createDeck(user, "Một");
		createEntry(user, deck, "[\"it's\"]", "[\"quả táo\"]", "");
		createEntry(user, deck, "[\"don’t\"]", "[\"đừng\"]", "");
		createEntry(user, deck, "[\"dog\"]", "[\"chó\"]", "");
		// "quả  táo" (hai khoảng trắng), "it’s" (nháy cong), "don't" (nháy thẳng).
		for (String q : List.of("qu%E1%BA%A3%20%20t%C3%A1o", "it%E2%80%99s", "don't")) {
			list(user, "?q=" + q).andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(1));
		}
	}

	@Test
	void searchMatchesEnglishVietnameseAndNote() throws Exception {
		AuthUser user = newUser();
		String deck = createDeck(user, "Một");
		createEntry(user, deck, "[\"zebra\"]", "[\"ngựa vằn\"]", "");
		createEntry(user, deck, "[\"cat\"]", "[\"mèo\"]", "");
		createEntry(user, deck, "[\"lion\"]", "[\"sư tử\"]", "ghi chú đặc biệt");
		list(user, "?q=zeb").andExpect(jsonPath("$.totalItems").value(1));
		list(user, "?q=van").andExpect(jsonPath("$.totalItems").value(1));
		list(user, "?q=dac%20biet").andExpect(jsonPath("$.totalItems").value(1))
			.andExpect(jsonPath("$.items[0].en[0]").value("lion"));
		list(user, "?q=%20%20").andExpect(jsonPath("$.totalItems").value(3));
	}

	@Test
	void percentAndUnderscoreDoNotMatchEverything() throws Exception {
		AuthUser user = newUser();
		String deck = createDeck(user, "Một");
		createEntry(user, deck, "[\"apple\"]", "[\"táo\"]", "");
		createEntry(user, deck, "[\"dog\"]", "[\"chó\"]", "");
		list(user, "?q=%25").andExpect(jsonPath("$.totalItems").value(0));
		list(user, "?q=_").andExpect(jsonPath("$.totalItems").value(0));
		list(user, "?q=%5C").andExpect(jsonPath("$.totalItems").value(0));
		list(user, "?q=a_p").andExpect(jsonPath("$.totalItems").value(0));
	}

	@Test
	void filtersByDeckAndReturns404ForAnotherUsersDeck() throws Exception {
		AuthUser alice = newUser();
		AuthUser bob = newUser();
		String deckA1 = createDeck(alice, "A1");
		String deckA2 = createDeck(alice, "A2");
		createEntry(alice, deckA1, "[\"one\"]", "[\"một\"]", "");
		createEntry(alice, deckA2, "[\"two\"]", "[\"hai\"]", "");
		list(alice, "").andExpect(jsonPath("$.totalItems").value(2));
		list(alice, "?deckId=" + deckA1).andExpect(jsonPath("$.totalItems").value(1))
			.andExpect(jsonPath("$.items[0].en[0]").value("one"));
		list(bob, "?deckId=" + deckA1).andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("DECK_NOT_FOUND"));
		list(bob, "").andExpect(jsonPath("$.totalItems").value(0));
	}

	@Test
	void supportsFourSortOrders() throws Exception {
		AuthUser user = newUser();
		UUID deck = UUID.fromString(createDeck(user, "Một"));
		Instant t = Instant.parse("2026-01-01T00:00:00Z");
		Entry banana = Entry.restore(UUID.randomUUID(), idOf(user), deck, List.of("Banana"), List.of("chuối"), "", 5,
				1, t, t);
		Entry apple = Entry.restore(UUID.randomUUID(), idOf(user), deck, List.of("apple"), List.of("táo"), "", 0, 9,
				t.plusSeconds(10), t);
		Entry cherry = Entry.restore(UUID.randomUUID(), idOf(user), deck, List.of("Cherry"), List.of("anh đào"), "",
				0, 2, t.plusSeconds(20), t);
		entries.saveAllAndFlush(List.of(banana, apple, cherry));
		assertThat(firstEns(user, "?sort=newest")).containsExactly("Cherry", "apple", "Banana");
		assertThat(firstEns(user, "")).containsExactly("Cherry", "apple", "Banana");
		assertThat(firstEns(user, "?sort=oldest")).containsExactly("Banana", "apple", "Cherry");
		assertThat(firstEns(user, "?sort=az")).containsExactly("apple", "Banana", "Cherry");
		assertThat(firstEns(user, "?sort=hardest")).containsExactly("apple", "Cherry", "Banana");
	}

	private UUID idOf(AuthUser user) {
		return user.id();
	}

	private List<String> firstEns(AuthUser user, String query) throws Exception {
		String body = json(list(user, query).andExpect(status().isOk()));
		return JsonPath.read(body, "$.items[*].en[0]");
	}

	@Test
	void pagingIsStableWhenEntriesShareCreatedAt() throws Exception {
		AuthUser user = newUser();
		UUID deck = UUID.fromString(createDeck(user, "Một"));
		Instant t = Instant.parse("2026-01-01T00:00:00Z");
		List<Entry> batch = new java.util.ArrayList<>();
		for (int i = 0; i < 120; i++) {
			batch.add(Entry.restore(UUID.randomUUID(), user.id(), deck, List.of("w" + i), List.of("từ" + i), "", 0, 0,
					t, t));
		}
		entries.saveAllAndFlush(batch);
		Set<String> seen = new HashSet<>();
		int[] expectedSizes = { 50, 50, 20 };
		for (int page = 0; page < 3; page++) {
			String body = json(list(user, "?size=50&page=" + page).andExpect(status().isOk())
				.andExpect(jsonPath("$.totalItems").value(120))
				.andExpect(jsonPath("$.totalPages").value(3))
				.andExpect(jsonPath("$.page").value(page))
				.andExpect(jsonPath("$.size").value(50)));
			List<String> ids = JsonPath.read(body, "$.items[*].id");
			assertThat(ids).hasSize(expectedSizes[page]);
			seen.addAll(ids);
		}
		assertThat(seen).hasSize(120);
	}

	@Test
	void sizeOver100OrUnknownSortReturns400() throws Exception {
		AuthUser user = newUser();
		list(user, "?size=101").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.errors[0].field").value("size"));
		list(user, "?size=0").andExpect(status().isBadRequest());
		list(user, "?page=-1").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("page"));
		list(user, "?sort=random").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.errors[0].field").value("sort"));
	}

	@Test
	void findsDuplicatesAcrossDecksIgnoringPunctuation() throws Exception {
		AuthUser user = newUser();
		String ielts = createDeck(user, "IELTS");
		String other = createDeck(user, "Khác");
		String id = createEntry(user, ielts, "[\"Big\",\"large\"]", "[\"to\"]", "");
		createEntry(user, other, "[\"small\"]", "[\"nhỏ\"]", "");
		duplicates(user, "{\"en\":[\"large!\"]}").andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(1))
			.andExpect(jsonPath("$[0].id").value(id))
			.andExpect(jsonPath("$[0].deckId").value(ielts))
			.andExpect(jsonPath("$[0].deckName").value("IELTS"))
			.andExpect(jsonPath("$[0].en[1]").value("large"))
			.andExpect(jsonPath("$[0].vi[0]").value("to"));
		duplicates(user, "{\"en\":[\"large!\"],\"excludeEntryId\":\"" + id + "\"}").andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(0));
		duplicates(user, "{\"en\":[\"nothing\"]}").andExpect(jsonPath("$.length()").value(0));
	}

	@Test
	void duplicateCheckOver200AnswersReturns400() throws Exception {
		AuthUser user = newUser();
		String many = java.util.stream.IntStream.range(0, 201)
			.mapToObj(i -> "\"w" + i + "\"")
			.collect(java.util.stream.Collectors.joining(","));
		duplicates(user, "{\"en\":[" + many + "]}").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.errors[0].field").value("en"))
			.andExpect(jsonPath("$.errors[0].message").value("Tối đa 200 đáp án mỗi lần kiểm tra"));
		String ok = java.util.stream.IntStream.range(0, 200)
			.mapToObj(i -> "\"w" + i + "\"")
			.collect(java.util.stream.Collectors.joining(","));
		duplicates(user, "{\"en\":[" + ok + "]}").andExpect(status().isOk());
	}

	@Test
	void neverReturnsOtherUsersEntries() throws Exception {
		AuthUser alice = newUser();
		AuthUser bob = newUser();
		String deck = createDeck(alice, "A");
		createEntry(alice, deck, "[\"secret\"]", "[\"bí mật\"]", "");
		list(bob, "?q=secret").andExpect(jsonPath("$.totalItems").value(0));
		duplicates(bob, "{\"en\":[\"secret\"]}").andExpect(jsonPath("$.length()").value(0));
		list(alice, "?q=secret").andExpect(jsonPath("$.totalItems").value(1));
	}

}
