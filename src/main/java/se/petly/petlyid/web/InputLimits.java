package se.petly.petlyid.web;

import java.nio.charset.StandardCharsets;

/**
 * The longest text each field accepts. The same numbers are used in three places, so a
 * too-long value is stopped early and never reaches the database as an error:
 *   1. the forms (maxlength="..." in the templates: the browser stops typing there),
 *   2. the server (@Size on the form classes, and the checks in the controllers, because
 *      anyone can send a request without using our forms),
 *   3. the database columns (varchar(...) in the Flyway files).
 * If you change a number here, change the template and, for a database field, add a
 * Flyway file that changes the column.
 */
public final class InputLimits {

    private InputLimits() {
    }

    /** app_user.email and login_attempt.email are varchar(255). */
    public static final int EMAIL = 255;

    public static final int PASSWORD_MIN = 10;
    /**
     * New passwords. Passwords are stored as bcrypt hashes, and bcrypt only reads the first
     * 72 bytes: Spring Security refuses anything longer (it used to crash registration with
     * an error page). 64 characters fits in 72 bytes unless the password has many å/ä/ö or
     * emoji, which {@link #passwordTooLong} catches.
     */
    public static final int PASSWORD_MAX = 64;
    /** Passwords people type to log in or confirm (they may have been set under an older, higher limit). */
    public static final int CURRENT_PASSWORD_MAX = 100;
    private static final int BCRYPT_MAX_BYTES = 72;

    /** Most text fields on the pet are short (Febo, after QA): "the longest that still looks good".
     *  Measured on phones, so each fits on one line where it is shown on the pet's page (the
     *  call button on 375 px and wider, e.g. iPhones; on smaller phones it wraps neatly).
     *  The columns are wider (pet_name, breed and contact_name are varchar(100), species_other
     *  varchar(40)), which leaves room for longer values saved before. */
    /** The pet's name: one line in the big heading. */
    public static final int PET_NAME = 20;
    /** The breed: one line after the animal ("Hund · Labrador"). */
    public static final int BREED = 30;
    /** The owner's own name for the animal when they pick Annat ("Marsvin"). */
    public static final int SPECIES_OTHER = 20;
    /** The owner's and the extra contact's names (Febo: back to 40). They are shown above the call
     *  buttons ("Kontakta min ägare Anna", "eller Erik"), where a long name wraps onto a second line. */
    public static final int CONTACT_NAME = 40;
    /** pet.contact_phone is varchar(50); 10 digits with spaces and dashes fit in this. */
    public static final int PHONE = 16;
    /**
     * A phone number: exactly 10 digits (Febo: a Swedish mobile number), with spaces, dashes or
     * brackets between them, e.g. 070-123 45 67. No +46, landline or foreign numbers. Empty is allowed here; whether a number is required is checked separately.
     */
    public static final String PHONE_PATTERN = "^$|^(?:[ ()-]*[0-9]){10}[ ()-]*$";
    /** The same rule for the pattern="..." attribute in the forms (see {@link #TEXT_HTML_PATTERN}). */
    public static final String PHONE_HTML_PATTERN = "(?:[ \\(\\)\\-]*[0-9]){10}[ \\(\\)\\-]*";
    /** The street address. pet.contact_address is varchar(300), which leaves room for addresses saved before. */
    public static final int ADDRESS = 40;
    /** The town (pet.contact_city is varchar(100)). Fits the longest Swedish postal towns. */
    public static final int CITY = 25;
    /** "123 45": five digits with an optional space. */
    public static final int POSTCODE = 6;
    /** A Swedish postcode, five digits, typed as "12345" or "123 45" (saved as "123 45").
     *  Empty is allowed here; whether it is required is checked by {@code CompleteAddress}. */
    public static final String POSTCODE_PATTERN = "^$|^\\s*[0-9]{3} ?[0-9]{2}\\s*$";
    /** The same rule for the pattern="..." attribute in the forms. */
    public static final String POSTCODE_HTML_PATTERN = "\\s*[0-9]{3} ?[0-9]{2}\\s*";
    /**
     * Names and the breed: letters only (å, ä, ö, é and so on included), with spaces, hyphens,
     * apostrophes, full stops and commas between words, e.g. "Anna-Karin", "O'Brien",
     * "Blandras, terrier". No digits or other symbols. Empty is allowed here.
     * The forms use {@link #TEXT_HTML_PATTERN}, the same rule written for the browser.
     */
    public static final String TEXT_PATTERN = "^[\\p{L}\\p{M}\\s.,'’-]*$";
    /** The address: the same as {@link #TEXT_PATTERN} plus digits and / (e.g. "Storgatan 12 B, 123 45 Lund", "Lgh 1102/3"). */
    public static final String ADDRESS_PATTERN = "^[\\p{L}\\p{M}0-9\\s.,'’/-]*$";
    /** The same rules for the pattern="..." attribute in the forms. Browsers read it with the
     *  JavaScript "v" flag, where - and / inside [...] must be escaped. */
    public static final String TEXT_HTML_PATTERN = "[\\p{L}\\p{M}\\s.,'’\\-]*";
    public static final String ADDRESS_HTML_PATTERN = "[\\p{L}\\p{M}0-9\\s.,'’\\/\\-]*";
    /** What owners may write in the description (the column, varchar(2000), has room for older, longer ones). */
    public static final int DESCRIPTION = 200;
    /** feedback.message is varchar(2000). */
    public static final int FEEDBACK_MESSAGE = 2000;
    /** pet.code is varchar(32) (generated codes are 8 characters). */
    public static final int TAG_CODE = 32;

    /** True if bcrypt can't store this new password (over 64 characters or over 72 bytes). */
    public static boolean passwordTooLong(String password) {
        return password != null && (password.length() > PASSWORD_MAX
                || password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES);
    }

    /** Cuts a value to at most max characters (null stays null). */
    public static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
