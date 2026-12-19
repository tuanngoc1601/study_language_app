package app.recallo.shared.text;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Hàm xử lý chữ dùng chung, cùng hành vi với bản TypeScript ở frontend
 * (normalize, stripDiacritics, splitAnswers, hasAnswer).
 */
public final class Text {

	private static final Pattern CURLY_APOSTROPHES = Pattern.compile("[‘’‛ʼ′`´]");
	private static final Pattern DOT_RUNS = Pattern.compile("\\.{2,}");
	private static final Pattern OUTER_APOSTROPHE =
			Pattern.compile("(?<![\\p{L}\\p{N}])'|'(?![\\p{L}\\p{N}])");
	private static final Pattern PUNCTUATION = Pattern.compile("(?!')\\p{P}");
	// Tương đương \s của JavaScript (có cờ u).
	private static final Pattern WHITESPACE = Pattern.compile("[\\s\\p{Z}\\uFEFF]+");
	private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{M}");

	private Text() {
	}

	/** NFC, chữ thường, nháy thẳng, bỏ dấu câu (giữ nháy trong từ), gộp khoảng trắng. */
	public static String normalize(String text) {
		String s = nfc(text).toLowerCase(Locale.ROOT);
		s = CURLY_APOSTROPHES.matcher(s).replaceAll("'");
		s = DOT_RUNS.matcher(s).replaceAll(" ");
		s = s.replace(".", "");
		s = OUTER_APOSTROPHE.matcher(s).replaceAll(" ");
		s = PUNCTUATION.matcher(s).replaceAll(" ");
		return collapse(s);
	}

	/** Bỏ dấu tiếng Việt, gồm cả đ thành d. */
	public static String stripDiacritics(String text) {
		String s = Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFD);
		s = COMBINING_MARKS.matcher(s).replaceAll("");
		return s.replace('đ', 'd').replace('Đ', 'D');
	}

	/** Gập hoa/thường và dấu, dùng cho tìm kiếm. */
	public static String fold(String text) {
		return stripDiacritics((text == null ? "" : text).toLowerCase(Locale.ROOT));
	}

	/** Khóa tìm kiếm: NFC, nháy thẳng, gộp khoảng trắng, rồi gập hoa/thường và dấu (dùng cho cả dữ liệu và truy vấn). */
	public static String searchKey(String text) {
		return fold(collapse(CURLY_APOSTROPHES.matcher(nfc(text)).replaceAll("'")));
	}

	/** Tách "big; large" thành danh sách đáp án. */
	public static List<String> splitAnswers(String text) {
		List<String> result = new ArrayList<>();
		for (String part : nfc(text).split(";", -1)) {
			String cleaned = collapse(part);
			if (!cleaned.isEmpty()) {
				result.add(cleaned);
			}
		}
		return result;
	}

	/** Phải có ít nhất một đáp án chấm được (không chỉ toàn dấu câu). */
	public static boolean hasAnswer(List<String> answers) {
		return answers != null && answers.stream().anyMatch(a -> !normalize(a).isEmpty());
	}

	/** Làm sạch đáp án để lưu: NFC, ";" thành ",", gộp khoảng trắng, bỏ rỗng và trùng. */
	public static List<String> cleanAnswers(List<String> raw) {
		List<String> result = new ArrayList<>();
		if (raw == null) {
			return result;
		}
		Set<String> seen = new HashSet<>();
		for (String item : raw) {
			String cleaned = collapse(nfc(item).replace(';', ','));
			if (!cleaned.isEmpty() && seen.add(normalize(cleaned))) {
				result.add(cleaned);
			}
		}
		return result;
	}

	private static String nfc(String text) {
		return Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFC);
	}

	private static String collapse(String s) {
		return WHITESPACE.matcher(s).replaceAll(" ").strip();
	}
}
