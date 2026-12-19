package app.recallo.practice.domain.grading;

/** Một đoạn liên tiếp của câu; {@code changed} = khác so với bên kia. */
public record DiffPart(String text, boolean changed) {
}
