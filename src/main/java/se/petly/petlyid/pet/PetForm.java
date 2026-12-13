package se.petly.petlyid.pet;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import se.petly.petlyid.web.InputLimits;

/** What an owner (or admin) can change on a pet. Add a field here, in Pet, in the
 *  database (new Flyway file) and in the templates to show/edit it. */
@CompleteAddress
public class PetForm {

    @NotBlank(message = "{error.petName.required}")
    @Size(max = InputLimits.PET_NAME, message = "{error.tooLong}")
    @Pattern(regexp = InputLimits.TEXT_PATTERN, message = "{error.lettersOnly}")
    private String petName;

    /** Null means "not chosen". An unknown value fails binding and shows a form error. */
    private Species species;

    @Size(max = InputLimits.SPECIES_OTHER, message = "{error.tooLong}")
    @Pattern(regexp = InputLimits.TEXT_PATTERN, message = "{error.lettersOnly}")
    private String speciesOther;

    /** One of the set backgrounds. Null keeps the default; an unknown value fails binding. */
    private PictureBackground background;

    @Size(max = InputLimits.BREED, message = "{error.tooLong}")
    @Pattern(regexp = InputLimits.TEXT_PATTERN, message = "{error.lettersOnly}")
    private String breed;

    @Size(max = InputLimits.DESCRIPTION, message = "{error.tooLong}")
    private String description;

    @Size(max = InputLimits.CONTACT_NAME, message = "{error.tooLong}")
    @Pattern(regexp = InputLimits.TEXT_PATTERN, message = "{error.lettersOnly}")
    private String contactName;

    @Size(max = InputLimits.PHONE, message = "{error.tooLong}")
    @Pattern(regexp = InputLimits.PHONE_PATTERN, message = "{error.phone.invalid}")
    private String contactPhone;

    /** Optional: the owner's home address, as street, postcode and town (all three or none, see CompleteAddress). */
    @Size(max = InputLimits.ADDRESS, message = "{error.tooLong}")
    @Pattern(regexp = InputLimits.ADDRESS_PATTERN, message = "{error.addressChars}")
    private String contactAddress;

    @Pattern(regexp = InputLimits.POSTCODE_PATTERN, message = "{error.address.postcodeFormat}")
    private String contactPostcode;

    @Size(max = InputLimits.CITY, message = "{error.tooLong}")
    @Pattern(regexp = InputLimits.TEXT_PATTERN, message = "{error.lettersOnly}")
    private String contactCity;

    /** An optional second person to call. Shown on the pet's page when filled in. */
    @Size(max = InputLimits.CONTACT_NAME, message = "{error.tooLong}")
    @Pattern(regexp = InputLimits.TEXT_PATTERN, message = "{error.lettersOnly}")
    private String secondContactName;

    @Size(max = InputLimits.PHONE, message = "{error.tooLong}")
    @Pattern(regexp = InputLimits.PHONE_PATTERN, message = "{error.phone.invalid}")
    private String secondContactPhone;

    /** The pet's version when the form was shown; sent back in a hidden field. */
    private Long version;

    public static PetForm from(Pet pet) {
        PetForm f = new PetForm();
        f.version = pet.getVersion();
        f.petName = pet.getPetName();
        f.species = pet.getSpecies();
        f.speciesOther = pet.getSpeciesOther();
        f.background = pet.getBackground();
        f.breed = pet.getBreed();
        f.description = pet.getDescription();
        f.contactName = pet.getContactName();
        f.contactPhone = pet.getContactPhone();
        f.contactAddress = pet.getContactAddress();
        f.contactPostcode = pet.getContactPostcode();
        f.contactCity = pet.getContactCity();
        f.secondContactName = pet.getSecondContactName();
        f.secondContactPhone = pet.getSecondContactPhone();
        return f;
    }

    public void applyTo(Pet pet) {
        pet.setPetName(clean(petName));
        pet.setSpecies(species);
        pet.setSpeciesOther(species == Species.OTHER ? clean(speciesOther) : null);
        pet.setBackground(background);
        pet.setBreed(clean(breed));
        pet.setDescription(clean(description));
        pet.setContactName(clean(contactName));
        pet.setContactPhone(clean(contactPhone));
        pet.setContactAddress(clean(contactAddress));
        pet.setContactPostcode(postcode(contactPostcode));
        pet.setContactCity(clean(contactCity));
        pet.setSecondContactName(clean(secondContactName));
        pet.setSecondContactPhone(clean(secondContactPhone));
    }

    /** "12345" or "123 45" becomes "123 45". */
    private static String postcode(String s) {
        String t = clean(s);
        if (t == null) return null;
        String digits = t.replace(" ", "");
        return digits.length() == 5 ? digits.substring(0, 3) + " " + digits.substring(3) : t;
    }

    private static String clean(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }
    public String getPetName() { return petName; }
    public void setPetName(String petName) { this.petName = petName; }
    public Species getSpecies() { return species; }
    public void setSpecies(Species species) { this.species = species; }
    public String getSpeciesOther() { return speciesOther; }
    public void setSpeciesOther(String speciesOther) { this.speciesOther = speciesOther; }
    public PictureBackground getBackground() { return background; }
    public void setBackground(PictureBackground background) { this.background = background; }
    public String getBreed() { return breed; }
    public void setBreed(String breed) { this.breed = breed; }
    public String getDescription() { return description; }
    /** Browsers send a line break as two characters (\r\n) but count it as one for maxlength,
     *  so text that fit in the box could fail the length check. Store plain \n instead. */
    public void setDescription(String description) {
        this.description = description == null ? null : description.replace("\r\n", "\n");
    }
    public String getContactName() { return contactName; }
    public void setContactName(String contactName) { this.contactName = contactName; }
    public String getContactPhone() { return contactPhone; }
    public void setContactPhone(String contactPhone) { this.contactPhone = contactPhone; }

    public String getSecondContactName() { return secondContactName; }
    public void setSecondContactName(String secondContactName) { this.secondContactName = secondContactName; }
    public String getSecondContactPhone() { return secondContactPhone; }
    public void setSecondContactPhone(String secondContactPhone) { this.secondContactPhone = secondContactPhone; }

    public String getContactAddress() { return contactAddress; }
    public void setContactAddress(String contactAddress) { this.contactAddress = contactAddress; }
    public String getContactPostcode() { return contactPostcode; }
    public void setContactPostcode(String contactPostcode) { this.contactPostcode = contactPostcode; }
    public String getContactCity() { return contactCity; }
    public void setContactCity(String contactCity) { this.contactCity = contactCity; }

    /** The owner's phone number is required, so whoever finds the pet can always call.
     *  Everything filled in is shown on the pet's page. The rest is optional. */
    @AssertTrue(message = "{error.contact.required}")
    public boolean isPhoneGiven() {
        return clean(contactPhone) != null;
    }
}
