package se.petly.petlyid.web;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetRepository;
import se.petly.petlyid.pet.PetService;
import se.petly.petlyid.security.CurrentUser;
import se.petly.petlyid.user.AppUser;

/**
 * An owner disconnects one of their own tags, e.g. to give it away ("Koppla bort brickan" at the
 * bottom of the edit page). A confirm page says that everything about the pet is deleted and not
 * kept, and asks for the password, like Delete account. A pet marked as lost can't be
 * disconnected: the confirm page explains that Lost must be turned off first.
 *
 * Afterwards: if it was the owner's last tag, a page asks whether they want to delete their
 * account too (admins can't, so they go straight back to My pets). Otherwise back to My pets.
 */
@Controller
public class DisconnectTagController {

    private final PetService petService;
    private final PetRepository pets;
    private final CurrentUser currentUser;
    private final PasswordEncoder encoder;
    private final Messages messages;

    public DisconnectTagController(PetService petService, PetRepository pets, CurrentUser currentUser,
                                   PasswordEncoder encoder, Messages messages) {
        this.petService = petService;
        this.pets = pets;
        this.currentUser = currentUser;
        this.encoder = encoder;
        this.messages = messages;
    }

    /** Confirm page. Nothing changes here. */
    @GetMapping("/pets/{code}/disconnect")
    public String confirm(@PathVariable String code, @AuthenticationPrincipal UserDetails principal, Model model) {
        AppUser me = currentUser.require(principal);
        return confirmPage(ownPet(code, me), me, model);
    }

    private String confirmPage(Pet pet, AppUser me, Model model) {
        model.addAttribute("me", me);
        model.addAttribute("pet", pet);
        model.addAttribute("name", petName(pet));
        return "disconnect-tag";
    }

    @PostMapping("/pets/{code}/disconnect")
    public String disconnect(@PathVariable String code, @RequestParam(defaultValue = "") String password,
                             @AuthenticationPrincipal UserDetails principal,
                             Model model, RedirectAttributes redirect) {
        AppUser me = currentUser.require(principal);
        Pet pet = ownPet(code, me);
        if (pet.isLost()) {
            return confirmPage(pet, me, model); // the page explains that Lost must be turned off first
        }
        if (password.length() > InputLimits.CURRENT_PASSWORD_MAX || !encoder.matches(password, me.getPasswordHash())) {
            model.addAttribute("passwordError", messages.get("deleteAccount.wrongPassword"));
            return confirmPage(pet, me, model);
        }
        String name = petName(pet); // the name is erased below
        petService.disconnectOwn(pet.getCode(), me);
        if (!me.isAdmin() && pets.findByOwnerOrderByPetNameAsc(me).isEmpty()) {
            redirect.addFlashAttribute("name", name);
            return "redirect:/my/disconnected";
        }
        redirect.addFlashAttribute("message", messages.get("flash.tagDisconnected", name));
        return "redirect:/my/pets";
    }

    /** After the last tag: "Do you want to delete your account too?" */
    @GetMapping("/my/disconnected")
    public String lastTagDisconnected(@AuthenticationPrincipal UserDetails principal) {
        AppUser me = currentUser.require(principal);
        if (me.isAdmin() || !pets.findByOwnerOrderByPetNameAsc(me).isEmpty()) {
            return "redirect:/my/pets"; // the question only makes sense with no tags left
        }
        return "disconnected";
    }

    /** The tag, if it is this user's own (admins use the admin page for other people's tags). */
    private Pet ownPet(String code, AppUser me) {
        Pet pet = petService.getEditable(code, me);
        if (!petService.isOwner(pet, me)) {
            throw new AccessDeniedException("Only the owner can disconnect a tag");
        }
        return pet;
    }

    private String petName(Pet pet) {
        return pet.getPetName() == null ? messages.get("editPet.yourPet") : pet.getPetName();
    }
}
