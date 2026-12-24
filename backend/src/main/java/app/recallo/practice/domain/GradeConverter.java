package app.recallo.practice.domain;

import app.recallo.shared.Grade;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter
class GradeConverter implements AttributeConverter<Grade, String> {

	@Override
	public String convertToDatabaseColumn(Grade attribute) {
		return attribute == null ? null : attribute.name().toLowerCase(java.util.Locale.ROOT);
	}

	@Override
	public Grade convertToEntityAttribute(String dbData) {
		return dbData == null ? null : Grade.valueOf(dbData.toUpperCase(java.util.Locale.ROOT));
	}

}
