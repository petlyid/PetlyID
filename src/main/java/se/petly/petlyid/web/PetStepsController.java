package se.petly.petlyid.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.validation.SmartValidator;
import org.springframework.web.bind.ServletRequestDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetForm;
import se.petly.petlyid.pet.PetService;
import se.petly.petlyid.security.CurrentUser;
import se.petly.petlyid.user.AppUser;

import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * The step-by-step form for a pet's information, with a progress bar on top, in Febo's order
 * of importance: 1 the pet (name, species, the owner's phone), 2 photo, 3 breed and
 * description, 4 contact (what to show about the owner, and an optional second contact
 * person), 5 review. For a new tag, step 1 is the activate page (claim.html); "Add details"
 * on the done screen after it continues at step 2.
 *
 * Each step is its own page and saves when Next is pressed, so a phone that locks halfway
 * loses nothing. Required: the name, the kind of animal and a phone number (step 1).
 * Steps 2 to 4 can be skipped. Every save goes through the same PetForm and version check as the
 * edit page; a step only changes its own fields.
 */
@Controller
public class PetStepsController {

    /** The review step; the steps before it have a form. */
    static final int LAST_STEP = 5;

    /** Which form fields each step sends; anything else in the request is ignored. */
    private static final List<Set<String>> STEP_FIELDS = List.of(
            Set.of("version", "petName", "species", "speciesOther", "contactPhone"),
            Set.of("version", "background"),
            Set.of("version", "breed", "description"),
            Set.of("version", "contactName", "contactAddress", "contactPostcode", "contactCity", "secondContactName", "secondContactPhone"));

    private final PetService petService;
    private final CurrentUser currentUser;
    private final Messages messages;
    private final SmartValidator validator;

    public PetStepsController(PetService petService, CurrentUser currentUser, Messages messages,
                              SmartValidator validator) {
        this.petService = petService;
        this.currentUser = currentUser;
        this.messages = messages;
        this.validator = validator;
    }

    @GetMapping("/pets/{code}/steps/{step}")
    public String show(@PathVariable String code, @PathVariable int step,
                       @RequestParam(required = false) String back,
                       @AuthenticationPrincipal UserDetails principal, Model model) {
        checkStep(step);
        Pet pet = petService.getEditable(code, currentUser.require(principal));
        model.addAttribute("form", PetForm.from(pet));
        model.addAttribute("backToList", isBackToList(back, step));
        return stepPage(pet, step, model);
    }

    /**
     * "Ändra uppgifter" on the preview: the list of details, one row per part. A row opens its
     * step with back=review, and saving that step comes back here instead of going on.
     */
    @GetMapping("/pets/{code}/steps/review")
    public String editList(@PathVariable String code,
                           @AuthenticationPrincipal UserDetails principal, Model model) {
        Pet pet = petService.getEditable(code, currentUser.require(principal));
        model.addAttribute("editList", true);
        return stepPage(pet, LAST_STEP, model);
    }

    /** Saves this step's fields and goes on to the next step. */
    @PostMapping("/pets/{code}/steps/{step}")
    public String save(@PathVariable String code, @PathVariable int step, HttpServletRequest request,
                       @RequestParam(required = false) String back,
                       @AuthenticationPrincipal UserDetails principal, Model model) {
        if (step < 1 || step >= LAST_STEP) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        boolean backToList = isBackToList(back, step);
        model.addAttribute("backToList", backToList);
        AppUser me = currentUser.require(principal);
        Pet pet = petService.getEditable(code, me); // checks permission before anything else

        // Start from what is saved, and let this step's fields overwrite only themselves
        PetForm form = PetForm.from(pet);
        ServletRequestDataBinder binder = new ServletRequestDataBinder(form, "form");
        Set<String> fields = STEP_FIELDS.get(step - 1);
        binder.setAllowedFields(fields.toArray(String[]::new));
        binder.bind(request);
        BindingResult result = binder.getBindingResult();
        validator.validate(form, result);
        // Febo's rule for this form: the name, the kind of animal and a phone number are needed
        if (step == 1 && form.getSpecies() == null && !result.hasFieldErrors("species")) {
            result.rejectValue("species", "steps.speciesRequired");
        }
        if (step == 1 && isBlank(form.getContactPhone()) && !result.hasFieldErrors("contactPhone")) {
            result.rejectValue("contactPhone", "steps.phoneRequired");
        }
        model.addAllAttributes(result.getModel());

        boolean stepHasErrors = result.getFieldErrors().stream()
                .anyMatch(e -> fields.contains(e.getField()));
        if (stepHasErrors) {
            return stepPage(pet, step, model);
        }
        try {
            petService.update(code, me, form);
        } catch (OptimisticLockingFailureException e) {
            model.addAttribute("error", messages.get(OwnerController.STALE_MESSAGE));
            return stepPage(pet, step, model);
        }
        return "redirect:/pets/" + pet.getCode() + "/steps/" + (backToList ? "review" : String.valueOf(step + 1));
    }

    /** The end, after "Ser bra ut!" on the preview: the same big "done" screen as after activating a tag, with the photo if there is one. */
    @GetMapping("/pets/{code}/steps/done")
    public String done(@PathVariable String code, @AuthenticationPrincipal UserDetails principal, Model model) {
        Pet pet = petService.getEditable(code, currentUser.require(principal));
        String name = pet.getPetName() == null ? messages.get("editPet.yourPet") : pet.getPetName();
        model.addAttribute("pet", pet);
        model.addAttribute("photoVersion",
                petService.photoUploadedAt(pet).map(Instant::toEpochMilli).orElse(null));
        model.addAttribute("heading", messages.get("steps.doneHeading", name));
        model.addAttribute("text", messages.get("steps.doneText"));
        model.addAttribute("primaryLabel", messages.get("steps.seePage"));
        model.addAttribute("primaryHref", "/t/" + pet.getCode());
        model.addAttribute("secondaryLabel", messages.get("editPet.myPets"));
        model.addAttribute("secondaryHref", "/my/pets");
        return "success";
    }

    private String stepPage(Pet pet, int step, Model model) {
        model.addAttribute("pet", pet);
        if (!model.containsAttribute("editList")) model.addAttribute("editList", false);
        if (!model.containsAttribute("backToList")) model.addAttribute("backToList", false);
        model.addAttribute("step", step);
        model.addAttribute("lastStep", LAST_STEP);
        model.addAttribute("photoVersion",
                petService.photoUploadedAt(pet).map(Instant::toEpochMilli).orElse(null));
        model.addAttribute("maxUploadMb", OwnerController.MAX_UPLOAD_MB);
        return "pet-steps";
    }

    /** A step opened from the list of details ("review"), which saving goes back to. Only the steps with a form. */
    private static boolean isBackToList(String back, int step) {
        return "review".equals(back) && step < LAST_STEP;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static void checkStep(int step) {
        if (step < 1 || step > LAST_STEP) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }
}
