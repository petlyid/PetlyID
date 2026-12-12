package se.petly.petlyid.web;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class RegisterForm {

    @NotBlank(message = "{error.email.required}")
    @Email(message = "{error.email.invalid}")
    @Size(max = InputLimits.EMAIL, message = "{error.tooLong}")
    private String email;

    @NotBlank(message = "{error.password.required}")
    @Size(min = InputLimits.PASSWORD_MIN, max = InputLimits.PASSWORD_MAX, message = "{error.password.length}")
    private String password;

    @Size(max = InputLimits.PASSWORD_MAX, message = "{error.password.mismatch}")
    private String confirmPassword;

    /** The tag being activated, when the visitor came from a scanned tag (hidden field). */
    private String tag;

    /** Honeypot: hidden from people, so only bots fill it in (the same field as on the contact form). */
    private String website;

    public String getWebsite() { return website; }
    public void setWebsite(String website) { this.website = website; }
    public String getTag() { return tag; }
    public void setTag(String tag) { this.tag = tag; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public String getConfirmPassword() { return confirmPassword; }
    public void setConfirmPassword(String confirmPassword) { this.confirmPassword = confirmPassword; }
}
