package app.recallo.vocabulary.persistence;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import app.recallo.vocabulary.domain.Entry;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;

/** Truy vấn native cho danh sách từ: tìm kiếm trên search_text, sắp xếp ổn định, phát hiện trùng bằng en_keys. */
@Repository
public class EntrySearchRepository {

	/** Mỗi khóa sắp xếp luôn kết thúc bằng id để phân trang ổn định. */
	public enum Sort {

		NEWEST("created_at desc, id desc"),
		OLDEST("created_at asc, id asc"),
		AZ("lower(en[1]) asc, id asc"),
		HARDEST("wrong_count desc, correct_count asc, created_at desc, id desc");

		private final String orderBy;

		Sort(String orderBy) {
			this.orderBy = orderBy;
		}

	}

	@PersistenceContext
	private EntityManager em;

	/** {@code foldedQuery} rỗng = không lọc; {@code deckId} null = mọi bộ. */
	@SuppressWarnings("unchecked")
	public List<Entry> search(UUID userId, UUID deckId, String foldedQuery, Sort sort, int offset, int limit) {
		Query query = em.createNativeQuery("select * from entries" + where(deckId, foldedQuery) + " order by "
				+ sort.orderBy + " limit :limit offset :offset", Entry.class);
		bind(query, userId, deckId, foldedQuery);
		query.setParameter("limit", limit);
		query.setParameter("offset", offset);
		return query.getResultList();
	}

	public long count(UUID userId, UUID deckId, String foldedQuery) {
		Query query = em.createNativeQuery("select count(*) from entries" + where(deckId, foldedQuery));
		bind(query, userId, deckId, foldedQuery);
		return ((Number) query.getSingleResult()).longValue();
	}

	/** Từ của người dùng có chung ít nhất một khóa; {@code keys} nối bằng ký tự điều khiển \u0001. */
	@SuppressWarnings("unchecked")
	public List<Entry> findDuplicates(UUID userId, List<String> keys, UUID excludeId, int limit) {
		Query query = em.createNativeQuery("select * from entries where user_id = :userId"
				+ " and en_keys && string_to_array(:keys, chr(1))"
				+ (excludeId != null ? " and id <> :excludeId" : "")
				+ " order by created_at desc, id desc limit :limit", Entry.class);
		query.setParameter("userId", userId);
		query.setParameter("keys", String.join("\u0001", keys));
		if (excludeId != null) {
			query.setParameter("excludeId", excludeId);
		}
		query.setParameter("limit", limit);
		return query.getResultList();
	}

	private static String where(UUID deckId, String foldedQuery) {
		return " where user_id = :userId" + (deckId != null ? " and deck_id = :deckId" : "")
				+ (foldedQuery.isEmpty() ? "" : " and search_text like :pattern escape '\\'");
	}

	private static void bind(Query query, UUID userId, UUID deckId, String foldedQuery) {
		query.setParameter("userId", userId);
		if (deckId != null) {
			query.setParameter("deckId", deckId);
		}
		if (!foldedQuery.isEmpty()) {
			query.setParameter("pattern", "%" + escapeLike(foldedQuery) + "%");
		}
	}

	static String escapeLike(String s) {
		return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
	}

}
