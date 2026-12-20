package app.recallo.practice.web;

import static app.recallo.identity.IdentityTestSupport.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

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
import app.recallo.practice.application.PracticeService;
import app.recallo.practice.persistence.PracticeQuestionRepository;
import app.recallo.shared.web.ApiException;
import app.recallo.vocabulary.domain.Deck;
import app.recallo.vocabulary.domain.Entry;
import app.recallo.vocabulary.persistence.DeckRepository;
import app.recallo.vocabulary.persistence.EntryRepository;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class PracticeAnswerApiTest {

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
	PracticeQuestionRepository questions;

	@Autowired
	PracticeService practice;

	private AuthUser newUser() {
		return IdentityTestSupport.verifiedUser(users, encoder, UUID.randomUUID() + "@gmail.com", "Matkhau123");
	}

	private Deck newDeck(AuthUser user) {
		return decks.saveAndFlush(Deck.create(user.id(), "Bộ " + UUID.randomUUID(), "", Instant.now()));
	}

	private Entry newEntry(AuthUser user, Deck deck, String en, String vi) {
		return entries.saveAndFlush(Entry.create(user.id(), deck.getId(), List.of(en), List.of(vi), "", Instant.now()));
	}

	private String body(ResultActions actions) throws Exception {
		return actions.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
	}

	/** Tạo phiên vi-en cho tất cả từ của bộ; trả về JSON trạng thái. */
	private String start(AuthUser user, Deck deck) throws Exception {
		String json = "{\"deckIds\":[\"" + deck.getId() + "\"],\"scope\":\"all\",\"direction\":\"vi-en\","
				+ "\"limit\":null,\"timeZone\":\"Asia/Ho_Chi_Minh\"}";
		return body(mvc.perform(post("/api/v1/practice-sessions").contentType(MediaType.APPLICATION_JSON)
			.content(json)
			.with(as(user))).andExpect(status().isCreated()));
	}

	private String state(AuthUser user, String sessionId) throws Exception {
		return body(mvc.perform(get("/api/v1/practice-sessions/" + sessionId).with(as(user))).andExpect(status().isOk()));
	}

	private ResultActions answer(AuthUser user, String sessionId, String questionId, String typed) throws Exception {
		String json = typed == null ? "{}" : "{\"typed\":\"" + typed + "\"}";
		return mvc.perform(post("/api/v1/practice-sessions/" + sessionId + "/questions/" + questionId + "/answers")
			.contentType(MediaType.APPLICATION_JSON)
			.content(json)
			.with(as(user)));
	}

	private ResultActions accept(AuthUser user, String sessionId, String questionId) throws Exception {
		return mvc.perform(post("/api/v1/practice-sessions/" + sessionId + "/questions/" + questionId + "/accept")
			.with(as(user)));
	}

	private ResultActions next(AuthUser user, String sessionId) throws Exception {
		return mvc.perform(post("/api/v1/practice-sessions/" + sessionId + "/next").with(as(user)));
	}

	private ResultActions finish(AuthUser user, String sessionId) throws Exception {
		return mvc.perform(post("/api/v1/practice-sessions/" + sessionId + "/finish").with(as(user)));
	}

	private static String promptOf(String json) {
		List<String> prompt = JsonPath.read(json, "$.current.prompt");
		return prompt.getFirst();
	}

	private static String questionId(String json) {
		return JsonPath.read(json, "$.current.id");
	}

	private static String sessionId(String json) {
		return JsonPath.read(json, "$.id");
	}

	private Entry reload(Entry entry) {
		return entries.findById(entry.getId()).orElseThrow();
	}

	@Test
	void fullFlowMatchesLegacyRetryRules() throws Exception {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		Entry apple = newEntry(user, deck, "apple", "quả táo");
		Entry cat = newEntry(user, deck, "banana", "quả chuối");
		Map<String, String> correct = Map.of("quả táo", "apple", "quả chuối", "banana");
		String s = start(user, deck);
		String id = sessionId(s);
		// Câu đầu tiên (A) trả lời sai.
		String first = promptOf(s);
		String second = first.equals("quả táo") ? "quả chuối" : "quả táo";
		s = body(answer(user, id, questionId(s), "zzz").andExpect(status().isOk())
			.andExpect(jsonPath("$.feedback.grade").value("wrong"))
			.andExpect(jsonPath("$.feedback.firstAttempt").value(true)));
		s = body(next(user, id).andExpect(status().isOk()).andExpect(jsonPath("$.feedback").doesNotExist()));
		// Câu B trả lời đúng.
		assertThat(promptOf(s)).isEqualTo(second);
		s = body(answer(user, id, questionId(s), correct.get(second)).andExpect(jsonPath("$.feedback.grade").value("correct")));
		s = body(next(user, id).andExpect(jsonPath("$.doneCount").value(1)));
		// Hỏi lại A: vẫn sai.
		assertThat(promptOf(s)).isEqualTo(first);
		s = body(answer(user, id, questionId(s), "yyy").andExpect(jsonPath("$.feedback.firstAttempt").value(false))
			.andExpect(jsonPath("$.feedback.grade").value("wrong")));
		s = body(next(user, id));
		assertThat(promptOf(s)).isEqualTo(first);
		// Gần đúng ở lượt hỏi lại: vẫn hỏi lại.
		String near = first.equals("quả táo") ? "aple" : "banan";
		s = body(answer(user, id, questionId(s), near).andExpect(jsonPath("$.feedback.grade").value("near")));
		s = body(next(user, id));
		assertThat(promptOf(s)).isEqualTo(first);
		s = body(answer(user, id, questionId(s), correct.get(first)).andExpect(jsonPath("$.feedback.grade").value("correct")));
		next(user, id).andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("finished"))
			.andExpect(jsonPath("$.score").value(50))
			.andExpect(jsonPath("$.answeredCount").value(2))
			.andExpect(jsonPath("$.current").doesNotExist())
			.andExpect(jsonPath("$.results.length()").value(2));
		Entry firstEntry = first.equals("quả táo") ? apple : cat;
		Entry secondEntry = first.equals("quả táo") ? cat : apple;
		assertThat(reload(firstEntry).getWrongCount()).isEqualTo(1);
		assertThat(reload(firstEntry).getCorrectCount()).isZero();
		assertThat(reload(secondEntry).getCorrectCount()).isEqualTo(1);
		assertThat(reload(secondEntry).getWrongCount()).isZero();
	}

	@Test
	void nearOnFirstAttemptIsNotRetried() throws Exception {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		Entry apple = newEntry(user, deck, "apple", "quả táo");
		String s = start(user, deck);
		String id = sessionId(s);
		answer(user, id, questionId(s), "aple").andExpect(status().isOk())
			.andExpect(jsonPath("$.feedback.grade").value("near"))
			.andExpect(jsonPath("$.feedback.diff").isNotEmpty())
			.andExpect(jsonPath("$.feedback.answers[0]").value("apple"));
		next(user, id).andExpect(jsonPath("$.status").value("finished")).andExpect(jsonPath("$.score").value(50));
		assertThat(reload(apple).getCorrectCount()).isZero();
		assertThat(reload(apple).getWrongCount()).isZero();
	}

	@Test
	void nearFeedbackReportsClosestRawAnswerIndex() throws Exception {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		entries.saveAndFlush(Entry.create(user.id(), deck.getId(), List.of("Joyful", "I'm Happy"), List.of("vui vẻ"), "",
				Instant.now()));
		String s = start(user, deck);
		answer(user, sessionId(s), questionId(s), "I'm hapy").andExpect(status().isOk())
			.andExpect(jsonPath("$.feedback.grade").value("near"))
			.andExpect(jsonPath("$.feedback.diff.answerIndex").value(1));
	}

	@Test
	void feedbackSurvivesReload() throws Exception {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		newEntry(user, deck, "apple", "quả táo");
		newEntry(user, deck, "cat", "con mèo");
		String s = start(user, deck);
		String id = sessionId(s);
		String qid = questionId(s);
		answer(user, id, qid, "zzz").andExpect(status().isOk());
		mvc.perform(get("/api/v1/practice-sessions/" + id).with(as(user)))
			.andExpect(jsonPath("$.feedback.grade").value("wrong"))
			.andExpect(jsonPath("$.feedback.firstAttempt").value(true))
			.andExpect(jsonPath("$.current.id").value(qid));
		next(user, id).andExpect(status().isOk());
		mvc.perform(get("/api/v1/practice-sessions/" + id).with(as(user)))
			.andExpect(jsonPath("$.feedback").doesNotExist());
	}

	@Test
	void acceptCountsAsCorrectAndAddsAnswer() throws Exception {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		Entry apple = newEntry(user, deck, "apple", "quả táo");
		String s = start(user, deck);
		String id = sessionId(s);
		String qid = questionId(s);
		answer(user, id, qid, "red; fruit").andExpect(jsonPath("$.feedback.grade").value("wrong"));
		accept(user, id, qid).andExpect(status().isOk())
			.andExpect(jsonPath("$.feedback.grade").value("correct"))
			.andExpect(jsonPath("$.feedback.diff").doesNotExist());
		Entry after = reload(apple);
		assertThat(after.getEn()).containsExactly("apple", "red, fruit");
		assertThat(after.getWrongCount()).isZero();
		assertThat(after.getCorrectCount()).isEqualTo(1);
		next(user, id).andExpect(jsonPath("$.status").value("finished")).andExpect(jsonPath("$.score").value(100));
	}

	@Test
	void acceptOnRetryKeepsFirstGrade() throws Exception {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		Entry apple = newEntry(user, deck, "apple", "quả táo");
		String s = start(user, deck);
		String id = sessionId(s);
		answer(user, id, questionId(s), "x").andExpect(status().isOk());
		s = body(next(user, id));
		String qid = questionId(s);
		answer(user, id, qid, "fruit").andExpect(status().isOk());
		accept(user, id, qid).andExpect(status().isOk());
		next(user, id).andExpect(jsonPath("$.status").value("finished")).andExpect(jsonPath("$.score").value(0));
		Entry after = reload(apple);
		assertThat(after.getWrongCount()).isEqualTo(1);
		assertThat(after.getCorrectCount()).isZero();
	}

	@Test
	void answeringTwiceIsRejected() throws Exception {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		newEntry(user, deck, "apple", "quả táo");
		String s = start(user, deck);
		String id = sessionId(s);
		String qid = questionId(s);
		answer(user, id, qid, "x").andExpect(status().isOk());
		answer(user, id, qid, "x").andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ALREADY_ANSWERED"));
		assertThat(questions.findById(UUID.fromString(qid)).orElseThrow().getAttempts()).isEqualTo(1);
	}

	@Test
	void concurrentAnswersCountOnce() throws Exception {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		Entry apple = newEntry(user, deck, "apple", "quả táo");
		String s = start(user, deck);
		UUID sid = UUID.fromString(sessionId(s));
		UUID qid = UUID.fromString(questionId(s));
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch go = new CountDownLatch(1);
		ExecutorService pool = Executors.newFixedThreadPool(2);
		try {
			List<Future<Object>> futures = new ArrayList<>();
			for (int i = 0; i < 2; i++) {
				Callable<Object> task = () -> {
					ready.countDown();
					go.await();
					try {
						return practice.answer(user.id(), sid, qid, "wrong");
					}
					catch (ApiException ex) {
						return ex;
					}
				};
				futures.add(pool.submit(task));
			}
			ready.await();
			go.countDown();
			int ok = 0;
			List<ApiException> failures = new ArrayList<>();
			for (Future<Object> f : futures) {
				Object r = f.get();
				if (r instanceof ApiException ex) {
					failures.add(ex);
				}
				else {
					ok++;
				}
			}
			assertThat(ok).isEqualTo(1);
			assertThat(failures).singleElement().satisfies(ex -> assertThat(ex.code()).isEqualTo("ALREADY_ANSWERED"));
		}
		finally {
			pool.shutdownNow();
		}
		assertThat(reload(apple).getWrongCount()).isEqualTo(1);
		assertThat(questions.findById(qid).orElseThrow().getAttempts()).isEqualTo(1);
	}

	@Test
	void rejectsOutOfTurnActions() throws Exception {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		newEntry(user, deck, "apple", "quả táo");
		newEntry(user, deck, "cat", "con mèo");
		String s = start(user, deck);
		String id = sessionId(s);
		String qid = questionId(s);
		next(user, id).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NOT_ANSWERED"));
		accept(user, id, qid).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NOTHING_TO_ACCEPT"));
		answer(user, id, UUID.randomUUID().toString(), "x").andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("QUESTION_NOT_FOUND"));
		String other = questions.findBySessionIdOrderByPosition(UUID.fromString(id))
			.stream()
			.filter(q -> !q.getId().toString().equals(qid))
			.findFirst()
			.orElseThrow()
			.getId()
			.toString();
		answer(user, id, other, "x").andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("NOT_CURRENT_QUESTION"));
		String answerFor = promptOf(s).equals("quả táo") ? "apple" : "cat";
		answer(user, id, qid, answerFor).andExpect(jsonPath("$.feedback.grade").value("correct"));
		accept(user, id, qid).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NOTHING_TO_ACCEPT"));
	}

	@Test
	void rejectsTooLongAnswer() throws Exception {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		newEntry(user, deck, "apple", "quả táo");
		String s = start(user, deck);
		String id = sessionId(s);
		String qid = questionId(s);
		answer(user, id, qid, "a".repeat(201)).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.errors[0].field").value("typed"))
			.andExpect(jsonPath("$.errors[0].message").value("Câu trả lời tối đa 200 ký tự"));
		answer(user, id, qid, "a".repeat(200)).andExpect(status().isOk());
	}

	@Test
	void finishScoresAnsweredQuestionsOnly() throws Exception {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		newEntry(user, deck, "apple", "quả táo");
		newEntry(user, deck, "cat", "con mèo");
		String s = start(user, deck);
		String id = sessionId(s);
		String qid = questionId(s);
		String answerFor = promptOf(s).equals("quả táo") ? "apple" : "cat";
		answer(user, id, qid, answerFor).andExpect(status().isOk());
		String finished = body(finish(user, id).andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("finished"))
			.andExpect(jsonPath("$.score").value(100))
			.andExpect(jsonPath("$.answeredCount").value(1))
			.andExpect(jsonPath("$.results.length()").value(2))
			.andExpect(jsonPath("$.results[1].firstGrade").doesNotExist()));
		assertThat(finished).contains("\"firstGrade\":\"correct\"");
		String again = body(finish(user, id).andExpect(status().isOk()));
		assertThat(JsonPath.<Object>read(again, "$")).isEqualTo(JsonPath.<Object>read(finished, "$"));
		answer(user, id, qid, "x").andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("SESSION_FINISHED"));
		next(user, id).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SESSION_FINISHED"));
	}

	@Test
	void finishWithoutAnswersScoresZero() throws Exception {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		newEntry(user, deck, "apple", "quả táo");
		String id = sessionId(start(user, deck));
		finish(user, id).andExpect(jsonPath("$.score").value(0)).andExpect(jsonPath("$.answeredCount").value(0));
	}

	@Test
	void otherUserCannotTouchSession() throws Exception {
		AuthUser owner = newUser();
		AuthUser other = newUser();
		Deck deck = newDeck(owner);
		newEntry(owner, deck, "apple", "quả táo");
		String s = start(owner, deck);
		String id = sessionId(s);
		String qid = questionId(s);
		answer(other, id, qid, "x").andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("SESSION_NOT_FOUND"));
		accept(other, id, qid).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("SESSION_NOT_FOUND"));
		next(other, id).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("SESSION_NOT_FOUND"));
		finish(other, id).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("SESSION_NOT_FOUND"));
		assertThatThrownBy(() -> practice.finish(other.id(), UUID.fromString(id))).isInstanceOf(ApiException.class);
	}

	@Test
	void deletedEntryIsStillGradedFromSnapshot() throws Exception {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		Entry apple = newEntry(user, deck, "apple", "quả táo");
		String s = start(user, deck);
		String id = sessionId(s);
		mvc.perform(delete("/api/v1/entries/" + apple.getId()).with(as(user))).andExpect(status().isNoContent());
		answer(user, id, questionId(s), "apple").andExpect(status().isOk())
			.andExpect(jsonPath("$.feedback.grade").value("correct"));
		next(user, id).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("finished"))
			.andExpect(jsonPath("$.score").value(100));
		assertThat(entries.findById(apple.getId())).isEmpty();
	}

	@Test
	void deletedEntryCanBeAcceptedWithoutError() throws Exception {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		Entry apple = newEntry(user, deck, "apple", "quả táo");
		String s = start(user, deck);
		String id = sessionId(s);
		mvc.perform(delete("/api/v1/entries/" + apple.getId()).with(as(user))).andExpect(status().isNoContent());
		answer(user, id, questionId(s), "pear").andExpect(status().isOk())
			.andExpect(jsonPath("$.feedback.grade").value("wrong"));
		accept(user, id, questionId(s)).andExpect(status().isOk());
		next(user, id).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("finished"));
	}

	@Test
	void editedEntryDoesNotChangeQuestion() throws Exception {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		Entry apple = newEntry(user, deck, "apple", "quả táo");
		String s = start(user, deck);
		String id = sessionId(s);
		mvc.perform(patch("/api/v1/entries/" + apple.getId()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"en\":[\"pear\"]}")
			.with(as(user))).andExpect(status().isOk());
		answer(user, id, questionId(s), "apple").andExpect(status().isOk())
			.andExpect(jsonPath("$.feedback.grade").value("correct"))
			.andExpect(jsonPath("$.feedback.answers[0]").value("apple"));
	}

	@Test
	void answersAreRateLimited() throws Exception {
		AuthUser user = newUser();
		Deck deck = newDeck(user);
		newEntry(user, deck, "apple", "quả táo");
		String s = start(user, deck);
		String id = sessionId(s);
		for (int i = 0; i < 120; i++) {
			answer(user, id, questionId(s), "zzz").andExpect(status().isOk());
			s = body(next(user, id).andExpect(status().isOk()));
		}
		answer(user, id, questionId(s), "zzz").andExpect(status().isTooManyRequests())
			.andExpect(jsonPath("$.code").value("RATE_LIMITED"));
	}

}
