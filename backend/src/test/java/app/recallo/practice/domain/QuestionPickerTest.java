package app.recallo.practice.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.random.RandomGenerator;

import org.junit.jupiter.api.Test;

import app.recallo.vocabulary.VocabularyApi.PracticeEntry;

class QuestionPickerTest {

	/** Bộ sinh số giả trả lần lượt các giá trị đã định (lặp vòng). */
	private static RandomGenerator sequence(double... values) {
		return new RandomGenerator() {
			private int index;

			@Override
			public long nextLong() {
				throw new UnsupportedOperationException();
			}

			@Override
			public double nextDouble() {
				return values[index++ % values.length];
			}
		};
	}

	private static List<PracticeEntry> entries(int count) {
		List<PracticeEntry> list = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			list.add(new PracticeEntry(UUID.randomUUID(), List.of("en" + i), List.of("vi" + i)));
		}
		return list;
	}

	@Test
	void shuffleKeepsAllItemsWithoutMutatingInput() {
		List<Integer> input = List.of(1, 2, 3, 4);

		assertThat(QuestionPicker.shuffle(input, sequence(0.0))).containsExactly(2, 3, 4, 1);
		assertThat(QuestionPicker.shuffle(input, new Random(7))).containsExactlyInAnyOrder(1, 2, 3, 4);
		assertThat(input).containsExactly(1, 2, 3, 4);
	}

	@Test
	void limitsQuestionCount() {
		RandomGenerator random = new Random(1);

		assertThat(QuestionPicker.pick(entries(12), Direction.VI_EN, 10, random)).hasSize(10);
		assertThat(QuestionPicker.pick(entries(12), Direction.EN_VI, null, random)).hasSize(12);
	}

	@Test
	void capsAllAtFiveHundred() {
		assertThat(QuestionPicker.pick(entries(600), Direction.VI_EN, null, new Random(1)))
				.hasSize(QuestionPicker.MAX_QUESTIONS).hasSize(500);
	}

	@Test
	void mixResolvesEachQuestion() {
		List<PickedQuestion> picked = QuestionPicker.pick(entries(6), Direction.MIX, null, new Random(3));
		assertThat(picked).noneMatch(q -> q.direction() == Direction.MIX);

		// 1 entry: shuffle không gọi nextDouble, nên giá trị đầu tiên quyết định chiều
		PickedQuestion low = QuestionPicker.pick(entries(1), Direction.MIX, null, sequence(0.2)).get(0);
		PickedQuestion high = QuestionPicker.pick(entries(1), Direction.MIX, null, sequence(0.7)).get(0);
		assertThat(low.direction()).isEqualTo(Direction.VI_EN);
		assertThat(high.direction()).isEqualTo(Direction.EN_VI);
	}

	@Test
	void fixedDirectionIsKept() {
		assertThat(QuestionPicker.pick(entries(8), Direction.EN_VI, null, new Random(5)))
				.allMatch(q -> q.direction() == Direction.EN_VI);
	}

}
