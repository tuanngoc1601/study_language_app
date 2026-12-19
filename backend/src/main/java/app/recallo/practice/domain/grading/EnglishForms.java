package app.recallo.practice.domain.grading;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Khai triển viết tắt tiếng Anh. Đầu vào đã qua {@code Text.normalize}.
 */
public final class EnglishForms {

	public static final int MAX_FORMS = 64;

	// 's chỉ là viết tắt sau những từ này; sau danh từ nó thường là sở hữu cách.
	private static final Pattern S_CONTRACTION = Pattern.compile(
			"\\b(he|she|it|that|this|there|here|who|what|where|when|why|how|everyone|everybody|everything"
					+ "|someone|somebody|something|nobody|nothing)'s\\b");
	private static final Pattern D_CONTRACTION = Pattern.compile("\\b([a-z]+)'d\\b");

	private static final Pattern CANT = Pattern.compile("\\bcan't\\b|\\bcannot\\b");
	private static final Pattern WONT = Pattern.compile("\\bwon't\\b");
	private static final Pattern SHANT = Pattern.compile("\\bshan't\\b");
	private static final Pattern AINT = Pattern.compile("\\bain't\\b");
	private static final Pattern NOT = Pattern.compile("n't\\b");
	private static final Pattern AINT_MARKED = Pattern.compile("ain’t");
	private static final Pattern I_AM = Pattern.compile("\\bi'm\\b");
	private static final Pattern LETS = Pattern.compile("\\blet's\\b");
	private static final Pattern ARE = Pattern.compile("'re\\b");
	private static final Pattern HAVE = Pattern.compile("'ve\\b");
	private static final Pattern WILL = Pattern.compile("'ll\\b");

	private EnglishForms() {
	}

	/**
	 * Các cách đọc tương đương của một chuỗi đã chuẩn hóa; dạng gốc luôn đứng đầu, tối đa {@link #MAX_FORMS}.
	 */
	public static List<String> of(String normalized) {
		String base = normalized;
		base = CANT.matcher(base).replaceAll("can not");
		base = WONT.matcher(base).replaceAll("will not");
		base = SHANT.matcher(base).replaceAll("shall not");
		base = AINT.matcher(base).replaceAll("ain’t"); // quá mơ hồ để khai triển
		base = NOT.matcher(base).replaceAll(" not");
		base = AINT_MARKED.matcher(base).replaceAll("ain't");
		base = I_AM.matcher(base).replaceAll("i am");
		base = LETS.matcher(base).replaceAll("let us");
		base = ARE.matcher(base).replaceAll(" are");
		base = HAVE.matcher(base).replaceAll(" have");
		base = WILL.matcher(base).replaceAll(" will");

		Set<String> forms = new LinkedHashSet<>();
		forms.add(normalized);
		Deque<String> pending = new ArrayDeque<>();
		pending.push(base);
		while (!pending.isEmpty() && forms.size() < MAX_FORMS) {
			String form = pending.pop();
			if (S_CONTRACTION.matcher(form).find()) {
				pending.push(S_CONTRACTION.matcher(form).replaceFirst("$1 has"));
				pending.push(S_CONTRACTION.matcher(form).replaceFirst("$1 is"));
			} else if (D_CONTRACTION.matcher(form).find()) {
				pending.push(D_CONTRACTION.matcher(form).replaceFirst("$1 had"));
				pending.push(D_CONTRACTION.matcher(form).replaceFirst("$1 would"));
			} else {
				forms.add(form);
			}
		}
		return List.copyOf(forms);
	}
}
