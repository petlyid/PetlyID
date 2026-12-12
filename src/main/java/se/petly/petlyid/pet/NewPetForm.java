package se.petly.petlyid.pet;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import se.petly.petlyid.web.InputLimits;

/**
 * The first step of a new tag: the pet's name, species and the owner's phone number, sent
 * with "Activate the tag". All three are needed. Everything else (photo, description, more
 * contact details) is added in the step-by-step form right after.
 */
public class NewPetForm {

    @NotBlank(message = "{error.petName.required}")
    @Size(max = InputLimits.PET_NAME, message = "{error.tooLong}")
    @Pattern(regexp = InputLimits.TEXT_PATTERN, message = "{error.lettersOnly}")
    private String petName;

    /** Required. An unknown value fails binding and shows a form error. */
    @NotNull(message = "{steps.speciesRequired}")
    private Species species;

    /** The owner's own name for the animal when they pick Annat. Optional. */
    @Size(max = InputLimits.SPECIES_OTHER, message = "{error.tooLong}")
    @Pattern(regexp = InputLimits.TEXT_PATTERN, message = "{error.lettersOnly}")
    private String speciesOther;

    @NotBlank(message = "{steps.phoneRequired}")
    @Size(max = InputLimits.PHONE, message = "{error.tooLong}")
    @Pattern(regexp = InputLimits.PHONE_PATTERN, message = "{error.phone.invalid}")
    private String contactPhone;

    public String getPetName() { return petName; }
    public void setPetName(String petName) { this.petName = petName; }
    public Species getSpecies() { return species; }
    public void setSpecies(Species species) { this.species = species; }
    public String getSpeciesOther() { return speciesOther; }
    public void setSpeciesOther(String speciesOther) { this.speciesOther = speciesOther; }
    public String getContactPhone() { return contactPhone; }
    public void setContactPhone(String contactPhone) { this.contactPhone = contactPhone; }
}
