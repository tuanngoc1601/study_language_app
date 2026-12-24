package app.recallo.identity.application;

/** Người dùng của phiên hiện tại không còn tồn tại (đã bị xóa); controller trả 401 và bỏ phiên. */
public class UserGoneException extends RuntimeException {

	public UserGoneException() {
		super("Người dùng không còn tồn tại");
	}

}
