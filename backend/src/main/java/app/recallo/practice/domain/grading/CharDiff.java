package app.recallo.practice.domain.grading;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Levenshtein và diff từng ký tự, tính theo code point Unicode (như {@code [...s]} của JS). */
public final class CharDiff {

	private CharDiff() {
	}

	private static int[][] distanceTable(int[] a, int[] b) {
		int[][] table = new int[a.length + 1][b.length + 1];
		for (int i = 0; i <= a.length; i++) {
			table[i][0] = i;
		}
		for (int j = 0; j <= b.length; j++) {
			table[0][j] = j;
		}
		for (int i = 1; i <= a.length; i++) {
			for (int j = 1; j <= b.length; j++) {
				table[i][j] = Math.min(Math.min(table[i - 1][j] + 1, table[i][j - 1] + 1),
						table[i - 1][j - 1] + (a[i - 1] == b[j - 1] ? 0 : 1));
			}
		}
		return table;
	}

	/** Khoảng cách Levenshtein đầy đủ. */
	public static int levenshtein(String a, String b) {
		int[] x = a.codePoints().toArray();
		int[] y = b.codePoints().toArray();
		return distanceTable(x, y)[x.length][y.length];
	}

	/**
	 * Khoảng cách đúng nếu {@code <= max}, ngược lại {@code max + 1}. Điều kiện: {@code max >= 0}.
	 * Dùng dải băng rộng {@code 2·max + 1}, thoát sớm khi chênh lệch độ dài vượt {@code max}.
	 */
	public static int levenshtein(String a, String b, int max) {
		if (max < 0) {
			throw new IllegalArgumentException("max must be >= 0");
		}
		int[] x = a.codePoints().toArray();
		int[] y = b.codePoints().toArray();
		int over = max + 1;
		if (Math.abs(x.length - y.length) > max) {
			return over;
		}
		int[] prev = new int[y.length + 1];
		int[] curr = new int[y.length + 1];
		Arrays.fill(prev, over);
		for (int j = 0; j <= Math.min(y.length, max); j++) {
			prev[j] = j;
		}
		for (int i = 1; i <= x.length; i++) {
			Arrays.fill(curr, over);
			int from = Math.max(1, i - max);
			int to = Math.min(y.length, i + max);
			if (i <= max) {
				curr[0] = i;
			}
			int rowMin = curr[0];
			for (int j = from; j <= to; j++) {
				int best = Math.min(prev[j] + 1, curr[j - 1] + 1);
				best = Math.min(best, prev[j - 1] + (x[i - 1] == y[j - 1] ? 0 : 1));
				curr[j] = Math.min(best, over);
				rowMin = Math.min(rowMin, curr[j]);
			}
			if (rowMin > max) {
				return over;
			}
			int[] swap = prev;
			prev = curr;
			curr = swap;
		}
		return Math.min(prev[y.length], over);
	}

	/** Đánh dấu ký tự khác nhau giữa câu đã gõ và đáp án. */
	public static Diff diff(String typed, String answer) {
		int[] a = typed.codePoints().toArray();
		int[] b = answer.codePoints().toArray();
		int[][] table = distanceTable(a, b);
		List<StringBuilder> leftText = new ArrayList<>();
		List<Boolean> leftChanged = new ArrayList<>();
		List<StringBuilder> rightText = new ArrayList<>();
		List<Boolean> rightChanged = new ArrayList<>();
		int i = a.length;
		int j = b.length;
		while (i > 0 || j > 0) {
			boolean same = i > 0 && j > 0 && a[i - 1] == b[j - 1];
			if (i > 0 && j > 0 && table[i][j] == table[i - 1][j - 1] + (same ? 0 : 1)) {
				prepend(leftText, leftChanged, a[--i], !same);
				prepend(rightText, rightChanged, b[--j], !same);
			} else if (i > 0 && table[i][j] == table[i - 1][j] + 1) {
				prepend(leftText, leftChanged, a[--i], true);
			} else {
				prepend(rightText, rightChanged, b[--j], true);
			}
		}
		return new Diff(toParts(leftText, leftChanged), toParts(rightText, rightChanged));
	}

	// Danh sách xây ngược: phần tử cuối là phần đầu câu; ký tự mới được ghép vào phần cuối.
	private static void prepend(List<StringBuilder> texts, List<Boolean> changed, int codePoint, boolean flag) {
		int last = texts.size() - 1;
		if (last >= 0 && changed.get(last) == flag) {
			texts.get(last).insert(0, Character.toString(codePoint));
		} else {
			texts.add(new StringBuilder(Character.toString(codePoint)));
			changed.add(flag);
		}
	}

	private static List<DiffPart> toParts(List<StringBuilder> texts, List<Boolean> changed) {
		List<DiffPart> parts = new ArrayList<>(texts.size());
		for (int k = texts.size() - 1; k >= 0; k--) {
			parts.add(new DiffPart(texts.get(k).toString(), changed.get(k)));
		}
		return parts;
	}
}
