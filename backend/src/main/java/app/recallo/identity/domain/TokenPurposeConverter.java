package app.recallo.identity.domain;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter
class TokenPurposeConverter implements AttributeConverter<TokenPurpose, String> {

	@Override
	public String convertToDatabaseColumn(TokenPurpose attribute) {
		return attribute == null ? null : attribute.dbValue();
	}

	@Override
	public TokenPurpose convertToEntityAttribute(String dbData) {
		return dbData == null ? null : TokenPurpose.fromDb(dbData);
	}

}
