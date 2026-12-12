package se.petly.petlyid.web;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import se.petly.petlyid.feedback.FeedbackService;

/** The feedback inbox: messages sent with the contact form. Admin-only (SecurityConfig: /admin/**). */
@Controller
@RequestMapping("/admin/feedback")
public class AdminFeedbackController {

    private final FeedbackService feedback;

    public AdminFeedbackController(FeedbackService feedback) {
        this.feedback = feedback;
    }

    @GetMapping
    public String inbox(Model model) {
        model.addAttribute("messages", feedback.all());
        model.addAttribute("unread", feedback.unreadCount());
        return "admin-feedback";
    }

    @PostMapping("/{id}/read")
    public String setRead(@PathVariable long id, @RequestParam boolean read) {
        feedback.setRead(id, read);
        return "redirect:/admin/feedback";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable long id) {
        feedback.delete(id);
        return "redirect:/admin/feedback";
    }
}
