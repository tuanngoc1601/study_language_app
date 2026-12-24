package app.recallo.practice.domain;


import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter
class SessionScopeConverter implements AttributeConverter<SessionScope, String> {

	@Override
	public String convertToDatabaseColumn(SessionScope attribute) {
		return attribute == null ? null : attribute.code();
	}

	@Override
	public SessionScope convertToEntityAttribute(String dbData) {
		return dbData == null ? null : SessionScope.fromCode(dbData);
	}

}
