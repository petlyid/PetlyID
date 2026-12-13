package se.petly.petlyid.pet;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Febo: the home address is optional, but if any of street, postcode and town is filled in,
 * all three must be. Each missing one gets its own error, on its own field, so it turns red
 * by itself (and the step pages, which only look at their own fields, see it).
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = CompleteAddress.Check.class)
public @interface CompleteAddress {

    String message() default "";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};

    class Check implements ConstraintValidator<CompleteAddress, PetForm> {
        @Override
        public boolean isValid(PetForm form, ConstraintValidatorContext context) {
            boolean street = filled(form.getContactAddress());
            boolean postcode = filled(form.getContactPostcode());
            boolean city = filled(form.getContactCity());
            if (street == postcode && postcode == city) return true; // all or none
            context.disableDefaultConstraintViolation();
            if (!street) missing(context, "contactAddress", "{error.address.streetRequired}");
            if (!postcode) missing(context, "contactPostcode", "{error.address.postcodeRequired}");
            if (!city) missing(context, "contactCity", "{error.address.cityRequired}");
            return false;
        }

        private static void missing(ConstraintValidatorContext context, String field, String message) {
            context.buildConstraintViolationWithTemplate(message).addPropertyNode(field).addConstraintViolation();
        }

        private static boolean filled(String s) {
            return s != null && !s.isBlank();
        }
    }
}
