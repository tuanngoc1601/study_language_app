package app.recallo.practice.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

import app.recallo.vocabulary.VocabularyApi.PracticeEntry;

/** Chọn câu thuần: xáo trộn, giới hạn số câu, resolve chiều {@code mix}. */
public final class QuestionPicker {

	public static final int MAX_QUESTIONS = 500;

	private QuestionPicker() {
	}

	/** Fisher–Yates; không sửa danh sách gốc. */
	public static <T> List<T> shuffle(List<T> items, RandomGenerator random) {
		List<T> copy = new ArrayList<>(items);
		for (int i = copy.size() - 1; i > 0; i--) {
			int j = (int) Math.floor(random.nextDouble() * (i + 1));
			T tmp = copy.get(i);
			copy.set(i, copy.get(j));
			copy.set(j, tmp);
		}
		return copy;
	}

	public static List<PickedQuestion> pick(List<PracticeEntry> entries, Direction direction, Integer limit,
			RandomGenerator random) {
		int max = Math.min(limit == null ? MAX_QUESTIONS : limit, MAX_QUESTIONS);
		List<PracticeEntry> shuffled = shuffle(entries, random);
		List<PickedQuestion> picked = new ArrayList<>();
		for (PracticeEntry entry : shuffled.subList(0, Math.min(max, shuffled.size()))) {
			Direction resolved = direction == Direction.MIX
					? (random.nextDouble() < 0.5 ? Direction.VI_EN : Direction.EN_VI)
					: direction;
			picked.add(new PickedQuestion(entry, resolved));
		}
		return picked;
	}

}
