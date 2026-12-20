package app.recallo.practice.web;

import static app.recallo.identity.IdentityTestSupport.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import app.recallo.TestcontainersConfig;
import app.recallo.identity.AuthUser;
import app.recallo.identity.IdentityTestSupport;
import app.recallo.identity.persistence.UserRepository;
import app.recallo.practice.domain.Direction;
import app.recallo.practice.domain.PracticeQuestion;
import app.recallo.practice.domain.PracticeSession;
import app.recallo.practice.domain.SessionScope;
import app.recallo.practice.persistence.PracticeQuestionRepository;
import app.recallo.practice.persistence.PracticeSessionRepository;
import app.recallo.vocabulary.domain.Deck;
import app.recallo.vocabulary.domain.Entry;
import app.recallo.vocabulary.persistence.DeckRepository;
import app.recallo.vocabulary.persistence.EntryRepository;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class PracticeSessionApiTest {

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

	@Autowired
	PracticeSessionRepository sessions;

	@Autowired
	PracticeQuestionRepository questions;

	@Autowired
	JdbcTemplate jdbc;

	private AuthUser newUser() {
		return IdentityTestSupport.verifiedUser(users, encoder, UUID.randomUUID() + "@gmail.com", "Matkhau123");
	}

	private Deck newDeck(AuthUser user) {
		return decks.saveAndFlush(Deck.create(user.id(), "Bộ " + UUID.randomUUID(), "", Instant.now()));
	}

	private Entry newEntry(AuthUser user, Deck deck, String en, String vi) {
		return entries.saveAndFlush(Entry.create(user.id(), deck.getId(), List.of(en), List.of(vi), "", Instant.now()));
	}

	private ResultActions create(AuthUser user, String body) throws Exception {
		return mvc.perform(post("/api/v1/practice-sessions").contentType(MediaType.APPLICATION_JSON)
			.content(body)
			.with(as(user)));
	}

	private String setup(Deck deck, String scope, String direction, String limit) {
		return "{\"deckIds\":[\"" + deck.getId() + "\"],\"scope\":\"" + scope + "\",\"direction\":\"" + direction
				+ "\",\"limit\":" + limit + ",\"timeZone\":\"Asia/Ho_Chi_Minh\"}";
	}

	private String body(ResultActions actions) throws Exception {
		return actions.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
	}

	@Test
	void createsSessionWithoutRevealingAnswers() throws Exception {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		newEntry(user, deck, "appleqx", "táo");
		newEntry(user, deck, "bananaqx", "chuối");
		newEntry(user, deck, "cherryqx", "anh đào");
		String json = body(create(user, setup(deck, "all", "vi-en", "10")).andExpect(status().isCreated())
			.andExpect(jsonPath("$.questionCount").value(3))
			.andExpect(jsonPath("$.status").value("in_progress"))
			.andExpect(jsonPath("$.direction").value("vi-en"))
			.andExpect(jsonPath("$.scope").value("all"))
			.andExpect(jsonPath("$.current.position").value(0))
			.andExpect(jsonPath("$.current.direction").value("vi-en"))
			.andExpect(jsonPath("$.feedback").doesNotExist())
			.andExpect(jsonPath("$.results.length()").value(0))
			.andExpect(jsonPath("$.doneCount").value(0)));
		assertThat(json).doesNotContain("qx");
		List<String> prompt = JsonPath.read(json, "$.current.prompt");
		assertThat(prompt).hasSize(1).isSubsetOf("táo", "chuối", "anh đào");
	}

	@Test
	void limitsQuestionsAndResolvesMix() throws Exception {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		for (int i = 0; i < 12; i++) {
			newEntry(user, deck, "word" + i, "từ" + i);
		}
		String json = body(create(user, setup(deck, "all", "mix", "5")).andExpect(status().isCreated())
			.andExpect(jsonPath("$.questionCount").value(5))
			.andExpect(jsonPath("$.direction").value("mix")));
		String id = JsonPath.read(json, "$.id");
		List<PracticeQuestion> saved = questions.findBySessionIdOrderByPosition(UUID.fromString(id));
		assertThat(saved).hasSize(5);
		assertThat(saved).allSatisfy(q -> assertThat(q.getDirection()).isIn(Direction.VI_EN, Direction.EN_VI));
	}

	@Test
	void rejectsInvalidSetup() throws Exception {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		String deckId = "\"" + deck.getId() + "\"";
		String ok = "\"scope\":\"all\",\"direction\":\"vi-en\",\"limit\":10,\"timeZone\":\"Asia/Ho_Chi_Minh\"";
		create(user, "{\"deckIds\":[]," + ok + "}").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.errors[0].field").value("deckIds"))
			.andExpect(jsonPath("$.errors[0].message").value("Chọn ít nhất một bộ từ"));
		create(user, "{\"deckIds\":[" + deckId + "],\"scope\":\"year\",\"direction\":\"vi-en\",\"limit\":10,"
				+ "\"timeZone\":\"Asia/Ho_Chi_Minh\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("scope"))
			.andExpect(jsonPath("$.errors[0].message").value("Phạm vi không hợp lệ"));
		create(user, "{\"deckIds\":[" + deckId + "],\"scope\":\"all\",\"direction\":\"x\",\"limit\":10,"
				+ "\"timeZone\":\"Asia/Ho_Chi_Minh\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("direction"))
			.andExpect(jsonPath("$.errors[0].message").value("Chiều hỏi không hợp lệ"));
		create(user, "{\"deckIds\":[" + deckId + "],\"scope\":\"all\",\"direction\":\"vi-en\",\"limit\":7,"
				+ "\"timeZone\":\"Asia/Ho_Chi_Minh\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("limit"))
			.andExpect(jsonPath("$.errors[0].message").value("Số câu không hợp lệ"));
		create(user, "{\"deckIds\":[" + deckId + "],\"scope\":\"all\",\"direction\":\"vi-en\",\"limit\":10,"
				+ "\"timeZone\":\"Mars/Olympus\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("timeZone"))
			.andExpect(jsonPath("$.errors[0].message").value("Múi giờ không hợp lệ"));
		String tooMany = java.util.stream.IntStream.range(0, 201)
			.mapToObj(i -> "\"" + UUID.randomUUID() + "\"")
			.collect(java.util.stream.Collectors.joining(","));
		create(user, "{\"deckIds\":[" + tooMany + "]," + ok + "}").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("deckIds"))
			.andExpect(jsonPath("$.errors[0].message").value("Tối đa 200 bộ từ"));
	}

	@Test
	void noMatchingEntriesIsConflict() throws Exception {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		newEntry(user, deck, "apple", "táo");
		create(user, setup(deck, "hard", "vi-en", "10")).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("NO_ENTRIES"))
			.andExpect(jsonPath("$.detail").value("Không có từ phù hợp với lựa chọn này"));
	}

	@Test
	void otherUsersDeckIsIgnored() throws Exception {
		AuthUser owner = newUser();
		AuthUser other = newUser();
		Deck deck = newDeck(owner);
		newEntry(owner, deck, "apple", "táo");
		create(other, setup(deck, "all", "vi-en", "10")).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("NO_ENTRIES"));
	}

	@Test
	void getRestoresCurrentQuestion() throws Exception {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		newEntry(user, deck, "apple", "táo");
		newEntry(user, deck, "pear", "lê");
		String created = body(create(user, setup(deck, "all", "vi-en", "10")).andExpect(status().isCreated()));
		String id = JsonPath.read(created, "$.id");
		String fetched = body(mvc.perform(get("/api/v1/practice-sessions/" + id).with(as(user)))
			.andExpect(status().isOk()));
		assertThat(JsonPath.<Object>read(fetched, "$")).isEqualTo(JsonPath.<Object>read(created, "$"));
	}

	@Test
	void otherUsersSessionIsNotFound() throws Exception {
		AuthUser owner = newUser();
		AuthUser other = newUser();
		Deck deck = newDeck(owner);
		newEntry(owner, deck, "apple", "táo");
		String created = body(create(owner, setup(deck, "all", "vi-en", "10")).andExpect(status().isCreated()));
		String id = JsonPath.read(created, "$.id");
		mvc.perform(get("/api/v1/practice-sessions/" + id).with(as(other))).andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("SESSION_NOT_FOUND"))
			.andExpect(jsonPath("$.detail").value("Không tìm thấy phiên luyện tập"));
		mvc.perform(get("/api/v1/practice-sessions/" + UUID.randomUUID()).with(as(other)))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("SESSION_NOT_FOUND"));
	}

	@Test
	void countsCandidates() throws Exception {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		newEntry(user, deck, "apple", "táo");
		newEntry(user, deck, "pear", "lê");
		newEntry(user, deck, "fig", "sung");
		String query = "?deckIds=" + deck.getId() + "&scope=%s&timeZone=Asia/Ho_Chi_Minh";
		mvc.perform(get("/api/v1/practice-sessions/candidates" + query.formatted("all")).with(as(user)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.count").value(3));
		mvc.perform(get("/api/v1/practice-sessions/candidates" + query.formatted("hard")).with(as(user)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.count").value(0));
		mvc.perform(get("/api/v1/practice-sessions/candidates?deckIds=" + deck.getId()
				+ "&scope=all&timeZone=Mars/Olympus").with(as(user)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("timeZone"));
		mvc.perform(get("/api/v1/practice-sessions/candidates?scope=all&timeZone=Asia/Ho_Chi_Minh").with(as(user)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("deckIds"));
	}

	private PracticeSession sourceWithThreeQuestions(AuthUser user, Deck deck, Entry a, Entry b, Entry c) {
		PracticeSession source = sessions.saveAndFlush(PracticeSession.create(user.id(), Direction.MIX,
				SessionScope.ALL, List.of(deck.getId()), null, 3, Instant.now()));
		PracticeQuestion q1 = questions.saveAndFlush(PracticeQuestion.create(source.getId(), a.getId(), 0,
				Direction.VI_EN, a.getVi(), a.getEn()));
		PracticeQuestion q2 = questions.saveAndFlush(PracticeQuestion.create(source.getId(), b.getId(), 1,
				Direction.EN_VI, b.getEn(), b.getVi()));
		PracticeQuestion q3 = questions.saveAndFlush(PracticeQuestion.create(source.getId(), c.getId(), 2,
				Direction.VI_EN, c.getVi(), c.getEn()));
		jdbc.update("update practice_questions set first_grade = 'correct' where id = ?", q1.getId());
		jdbc.update("update practice_questions set first_grade = 'near' where id = ?", q2.getId());
		jdbc.update("update practice_questions set first_grade = 'wrong' where id = ?", q3.getId());
		return source;
	}

	@Test
	void retryUsesWrongAndNearQuestions() throws Exception {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		Entry a = newEntry(user, deck, "apple", "táo");
		Entry b = newEntry(user, deck, "pear", "lê");
		Entry c = newEntry(user, deck, "fig", "sung");
		PracticeSession source = sourceWithThreeQuestions(user, deck, a, b, c);
		String json = body(create(user, "{\"sourceSessionId\":\"" + source.getId() + "\"}")
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.questionCount").value(2))
			.andExpect(jsonPath("$.scope").value("retry"))
			.andExpect(jsonPath("$.direction").value("mix")));
		UUID id = UUID.fromString(JsonPath.read(json, "$.id"));
		List<PracticeQuestion> saved = questions.findBySessionIdOrderByPosition(id);
		assertThat(saved).extracting(PracticeQuestion::getEntryId).containsExactlyInAnyOrder(b.getId(), c.getId());
		assertThat(saved).filteredOn(q -> q.getEntryId().equals(b.getId()))
			.singleElement()
			.satisfies(q -> assertThat(q.getDirection()).isEqualTo(Direction.EN_VI));
		assertThat(saved).filteredOn(q -> q.getEntryId().equals(c.getId()))
			.singleElement()
			.satisfies(q -> assertThat(q.getDirection()).isEqualTo(Direction.VI_EN));
		assertThat(sessions.findById(id).orElseThrow().getSourceSessionId()).isEqualTo(source.getId());
	}

	@Test
	void retrySkipsDeletedEntriesAndRejectsEmpty() throws Exception {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		Entry a = newEntry(user, deck, "apple", "táo");
		Entry b = newEntry(user, deck, "pear", "lê");
		Entry c = newEntry(user, deck, "fig", "sung");
		PracticeSession source = sourceWithThreeQuestions(user, deck, a, b, c);
		entries.deleteById(b.getId());
		entries.flush();
		create(user, "{\"sourceSessionId\":\"" + source.getId() + "\"}").andExpect(status().isCreated())
			.andExpect(jsonPath("$.questionCount").value(1));

		jdbc.update("update practice_questions set first_grade = 'correct' where session_id = ?", source.getId());
		create(user, "{\"sourceSessionId\":\"" + source.getId() + "\"}").andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("NO_ENTRIES"));

		AuthUser other = newUser();
		create(other, "{\"sourceSessionId\":\"" + source.getId() + "\"}").andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("SESSION_NOT_FOUND"));
	}

}
