package app.recallo.identity.application;

import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import app.recallo.identity.domain.User;
import app.recallo.identity.domain.UserIdentity;
import app.recallo.identity.persistence.UserIdentityRepository;
import app.recallo.identity.persistence.UserRepository;

/** Thông tin tài khoản hiện tại, luôn đọc lại từ DB (không tin dữ liệu trong phiên). */
@Service
public class ProfileService {

	private final UserRepository users;

	private final UserIdentityRepository identities;

	private final Clock clock;

	public ProfileService(UserRepository users, UserIdentityRepository identities, Clock clock) {
		this.users = users;
		this.identities = identities;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public Optional<Profile> find(UUID userId) {
		return users.findById(userId).map(this::toProfile);
	}

	@Transactional
	public Optional<Profile> rename(UUID userId, String displayName) {
		return users.findById(userId).map(user -> {
			user.rename(displayName, clock.instant());
			return toProfile(user);
		});
	}

	private Profile toProfile(User user) {
		return new Profile(user.getId(), user.getEmail(), user.getDisplayName(), user.hasPassword(),
				identities.findByUserId(user.getId()).stream().map(UserIdentity::getProvider).sorted().toList());
	}

	public record Profile(UUID id, String email, String displayName, boolean hasPassword, List<String> providers) {
	}

}
