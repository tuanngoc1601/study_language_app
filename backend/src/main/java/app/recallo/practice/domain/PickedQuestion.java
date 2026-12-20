package app.recallo.practice.domain;

import app.recallo.vocabulary.VocabularyApi.PracticeEntry;

/** Một câu được chọn; {@code direction} đã resolve, không bao giờ là {@code MIX}. */
public record PickedQuestion(PracticeEntry entry, Direction direction) {
}
