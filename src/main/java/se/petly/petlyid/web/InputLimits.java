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

    /** Every text field on the pet takes at most 40 characters, except the description (Febo).
     *  The columns are as wide or wider (pet_name, breed and contact_name are varchar(100),
     *  species_other varchar(40)), which leaves room for values saved before. */
    /** The pet's name and the owner's own name for the animal are shorter: at most 28 characters (Febo). */
    public static final int PET_NAME = 28;
    public static final int BREED = 40;
    /** The owner's own name for the animal when they pick Annat ("Marsvin"). */
    public static final int SPECIES_OTHER = 28;
    public static final int CONTACT_NAME = 40;
    /** pet.contact_phone is varchar(50), but a phone number is never longer than this (spaces included). */
    public static final int PHONE = 20;
    /**
     * A phone number: an optional + and 6 to 15 digits (the international maximum), with spaces,
     * dashes or brackets between them, e.g. 070-123 45 67 or +46 70 123 45 67. Empty is allowed
     * here; whether a number is required is checked separately.
     */
    public static final String PHONE_PATTERN = "^$|^\\+?(?:[ ()-]*[0-9]){6,15}[ ()-]*$";
    /** pet.contact_address is varchar(300), which leaves room for addresses saved before. */
    public static final int ADDRESS = 40;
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
