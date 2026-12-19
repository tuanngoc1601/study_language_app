package app.recallo.vocabulary.application;

import java.time.Clock;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import app.recallo.identity.UserRegistered;
import app.recallo.vocabulary.domain.Deck;
import app.recallo.vocabulary.persistence.DeckRepository;

/** Tài khoản mới có sẵn bộ "Từ của tôi". */
@Component
public class DefaultDeckListener {

	private final DeckRepository decks;

	private final Clock clock;

	public DefaultDeckListener(DeckRepository decks, Clock clock) {
		this.decks = decks;
		this.clock = clock;
	}

	@ApplicationModuleListener
	public void on(UserRegistered event) {
		if (decks.countByUserId(event.userId()) == 0) {
			decks.save(Deck.create(event.userId(), Deck.DEFAULT_NAME, "", clock.instant()));
		}
	}

}
