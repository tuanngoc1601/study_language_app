package app.recallo.practice.domain;


import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter
class SessionStatusConverter implements AttributeConverter<SessionStatus, String> {

	@Override
	public String convertToDatabaseColumn(SessionStatus attribute) {
		return attribute == null ? null : attribute.code();
	}

	@Override
	public SessionStatus convertToEntityAttribute(String dbData) {
		return dbData == null ? null : SessionStatus.fromCode(dbData);
	}

}
