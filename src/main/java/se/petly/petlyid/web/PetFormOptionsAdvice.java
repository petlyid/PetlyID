package se.petly.petlyid.web;

import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import se.petly.petlyid.pet.PictureBackground;
import se.petly.petlyid.pet.Species;

/**
 * The choices on the pet forms: the edit page (OwnerController) and the step-by-step form
 * (PetStepsController). In one place, so both forms always offer the same species and backgrounds.
 */
@ControllerAdvice(assignableTypes = {OwnerController.class, PetStepsController.class})
public class PetFormOptionsAdvice {

    /** The species choices. */
    @ModelAttribute("speciesOptions")
    public Species[] speciesOptions() {
        return Species.values();
    }

    /** The background colour choices for the pet's picture. */
    @ModelAttribute("backgroundOptions")
    public PictureBackground[] backgroundOptions() {
        return PictureBackground.values();
    }
}
