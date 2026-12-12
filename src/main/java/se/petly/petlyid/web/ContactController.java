package se.petly.petlyid.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import se.petly.petlyid.feedback.FeedbackService;
import se.petly.petlyid.security.ClientIp;

/**
 * "Kontakta oss": anyone can send feedback about the website. The message is saved for
 * admins (/admin/feedback) instead of emailed, so Petly ID's address stays hidden.
 */
@Controller
public class ContactController {

    private final FeedbackService feedback;

    public ContactController(FeedbackService feedback) {
        this.feedback = feedback;
    }

    @GetMapping("/contact")
    public String form(@AuthenticationPrincipal UserDetails principal, Model model) {
        ContactForm form = new ContactForm();
        if (principal != null) {
            form.setEmail(principal.getUsername()); // logged in: suggest their own address for a reply
        }
        model.addAttribute("form", form);
        return "contact";
    }

    @PostMapping("/contact")
    public String send(@Valid @ModelAttribute("form") ContactForm form, BindingResult result,
                       HttpServletRequest request, Model model) {
        if (form.getWebsite() != null && !form.getWebsite().isBlank()) {
            // Only a bot fills in the hidden field. Pretend it worked, so it doesn't try again.
            return "redirect:/contact?sent";
        }
        if (result.hasErrors()) {
            return "contact";
        }
        // the visitor's real address (Cloudflare's True-Client-IP), which they can't fake
        if (feedback.send(form.getMessage(), form.getEmail(), ClientIp.of(request)) == FeedbackService.Result.TOO_MANY) {
            model.addAttribute("tooMany", true);
            return "contact";
        }
        return "redirect:/contact?sent";
    }
}
