package app.recallo.identity.web;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.nio.charset.StandardCharsets;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

/** Mật khẩu 8–128 ký tự và tối đa 72 byte UTF-8 (giới hạn của bcrypt). */
@Documented
@Constraint(validatedBy = ValidPassword.Validator.class)
@Target({ ElementType.RECORD_COMPONENT, ElementType.FIELD, ElementType.PARAMETER })
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidPassword {

	String message() default "Mật khẩu cần 8–128 ký tự";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

	int MAX_BYTES = 72;

	class Validator implements ConstraintValidator<ValidPassword, String> {

		@Override
		public boolean isValid(String value, ConstraintValidatorContext context) {
			if (value == null || value.length() < 8 || value.length() > 128) {
				return false;
			}
			if (value.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
				context.disableDefaultConstraintViolation();
				context.buildConstraintViolationWithTemplate("Mật khẩu quá dài").addConstraintViolation();
				return false;
			}
			return true;
		}

	}

}
