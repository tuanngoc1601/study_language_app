package app.recallo.practice.domain;


import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter
class DirectionConverter implements AttributeConverter<Direction, String> {

	@Override
	public String convertToDatabaseColumn(Direction attribute) {
		return attribute == null ? null : attribute.code();
	}

	@Override
	public Direction convertToEntityAttribute(String dbData) {
		return dbData == null ? null : Direction.fromCode(dbData);
	}

}
