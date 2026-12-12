package se.petly.petlyid.web;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The contact form (/contact). */
public class ContactForm {

    @NotBlank(message = "{contact.messageRequired}")
    @Size(max = InputLimits.FEEDBACK_MESSAGE, message = "{error.tooLong}")
    private String message;

    /** Optional: only if they want an answer. */
    @Email(message = "{error.email.invalid}")
    @Size(max = InputLimits.EMAIL, message = "{error.tooLong}")
    private String email;

    /** Honeypot: hidden from people, so only bots fill it in. */
    private String website;

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getWebsite() { return website; }
    public void setWebsite(String website) { this.website = website; }
}
