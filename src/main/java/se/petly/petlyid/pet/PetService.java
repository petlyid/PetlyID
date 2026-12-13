package se.petly.petlyid.pet;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import se.petly.petlyid.VersionCheck;
import se.petly.petlyid.user.AppUser;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * All rules about who may do what with a tag live here, so they apply no matter
 * which page or button is used.
 */
@Service
@Transactional
public class PetService {

    /** No I, O, 0 or 1, so printed codes can't be misread. */
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 8;
    private static final String RETIRED_MESSAGE = "This tag is no longer in use";

    private final PetRepository pets;
    private final PetPhotoRepository photos;
    private final PhotoProcessor photoProcessor;
    private final SecureRandom random = new SecureRandom();

    public PetService(PetRepository pets, PetPhotoRepository photos, PhotoProcessor photoProcessor) {
        this.pets = pets;
        this.photos = photos;
        this.photoProcessor = photoProcessor;
    }

    public static String normalize(String code) {
        return code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
    }

    @Transactional(readOnly = true)
    public Pet get(String code) {
        return pets.findById(normalize(code))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tag not found"));
    }

    /** Owners may edit their own pets; admins may edit every pet. */
    public boolean canEdit(Pet pet, AppUser user) {
        if (user == null) return false;
        if (user.isAdmin()) return true;
        return pet.getOwner() != null && pet.getOwner().getId().equals(user.getId());
    }

    public Pet getEditable(String code, AppUser user) {
        Pet pet = get(code);
        if (pet.isRetired()) {
            throw new ResponseStatusException(HttpStatus.GONE, RETIRED_MESSAGE);
        }
        if (!canEdit(pet, user)) {
            throw new AccessDeniedException("You can only edit your own pets");
        }
        return pet;
    }

    /** Throws OptimisticLockingFailureException if someone saved the pet after the form was shown. */
    public void update(String code, AppUser user, PetForm form) {
        Pet pet = getEditable(code, user);
        VersionCheck.check(form.getVersion(), pet.getVersion());
        form.applyTo(pet); // saved automatically when the transaction ends
    }

    // ---------- lost and found ----------

    /**
     * Reports the pet as lost (lost = true) or found again (false). Owners may do this for their
     * own pets, admins for every pet. Setting the state it already has changes nothing, so
     * pressing the button twice, or in two tabs, is harmless.
     */
    public Pet setLost(String code, AppUser user, boolean lost) {
        Pet pet = getEditable(code, user);
        if (lost) {
            pet.markLost();
        } else {
            pet.markFound();
        }
        return pet;
    }

    // ---------- the pet's photo ----------

    /**
     * Shrinks the upload, strips its EXIF data (PhotoProcessor) and stores it as the tag's photo,
     * replacing any earlier one. Throws InvalidPhotoException if the file isn't a usable picture.
     */
    public void setPhoto(String code, AppUser user, byte[] upload) {
        Pet pet = getEditable(code, user);
        byte[] jpeg = photoProcessor.toStoredJpeg(upload);
        PetPhoto photo = photos.findById(pet.getCode()).orElseGet(() -> new PetPhoto(pet.getCode()));
        photo.replace(jpeg);
        photos.save(photo);
        pet.touch(); // the tag page's "updated" date
    }

    public void removePhoto(String code, AppUser user) {
        Pet pet = getEditable(code, user);
        if (photos.existsById(pet.getCode())) {
            photos.deleteById(pet.getCode());
            pet.touch();
        }
    }

    /** The upload time of the tag's photo, if it has one (used to build a cache-safe photo URL). */
    @Transactional(readOnly = true)
    public Optional<Instant> photoUploadedAt(Pet pet) {
        return photos.findUploadedAt(pet.getCode());
    }

    /**
     * Tag code -> photo version (upload time in ms) for those of these pets that have a photo,
     * in one query. The others show their cartoon. Used by My pets.
     */
    @Transactional(readOnly = true)
    public Map<String, Long> photoVersions(List<Pet> pets) {
        Map<String, Long> versions = new HashMap<>();
        if (pets.isEmpty()) {
            return versions;
        }
        for (Object[] row : photos.findUploadedAtByCodes(pets.stream().map(Pet::getCode).toList())) {
            versions.put((String) row[0], ((Instant) row[1]).toEpochMilli());
        }
        return versions;
    }

    /** The photo a visitor may see: only for activated tags in use, the same rule as the tag page. */
    @Transactional(readOnly = true)
    public PetPhoto getPublicPhoto(String code) {
        Pet pet = get(code);
        if (pet.isRetired() || !pet.isClaimed()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No photo");
        }
        return photos.findById(pet.getCode())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No photo"));
    }

    /**
     * Whoever has the physical tag activates it by linking it to their account.
     * The check and the write happen in one UPDATE, so if two people claim at the
     * same moment only one can win.
     */
    public Pet claim(String code, AppUser user) {
        String normalized = normalize(code);
        int claimed = pets.claimIfUnowned(normalized, user, Instant.now());
        Pet pet = get(normalized); // 404 if the tag doesn't exist
        if (pet.isRetired()) {
            throw new ResponseStatusException(HttpStatus.GONE, RETIRED_MESSAGE);
        }
        if (claimed == 0 && !pet.getOwner().getId().equals(user.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This tag is already activated by someone else");
        }
        return pet;
    }

    /**
     * Activates the tag for this user and gives the pet its name, species and the owner's
     * phone number, in one
     * transaction: if the tag turns out to be taken, nothing is saved.
     */
    public Pet claimAsNewPet(String code, AppUser user, NewPetForm form) {
        boolean wasFree = !get(code).isClaimed();
        Pet pet = claim(code, user); // throws if someone else got it first
        if (wasFree) { // a second press of the button must not rename a pet already set up
            pet.setPetName(form.getPetName().trim());
            pet.setSpecies(form.getSpecies());
            String other = form.getSpeciesOther() == null ? "" : form.getSpeciesOther().trim();
            pet.setSpeciesOther(form.getSpecies() == Species.OTHER && !other.isEmpty() ? other : null);
            pet.setContactPhone(form.getContactPhone() == null ? null : form.getContactPhone().trim());
        }
        return pet; // saved automatically when the transaction ends
    }

    // ---------- admin only (checked by SecurityConfig for /admin/**) ----------

    /**
     * Creates new, unclaimed tags. If a code already exists, the primary key rejects it
     * (DataIntegrityViolationException) and the whole batch is rolled back.
     */
    public List<Pet> generate(int count) {
        List<Pet> created = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            // flush now, so a duplicate fails here as a DataIntegrityViolationException
            created.add(pets.saveAndFlush(new Pet(newUniqueCode())));
        }
        return created;
    }

    /**
     * Unlinks the tag and clears the old owner's pet and contact details and photo, so the
     * next owner never sees them. Throws OptimisticLockingFailureException if the tag changed
     * since the admin page was shown.
     */
    public void release(String code, Long version) {
        Pet pet = get(code);
        VersionCheck.check(version, pet.getVersion());
        eraseOwnerData(pet);
    }

    /**
     * The owner disconnects their own tag, e.g. to give it away: the same erase as the admin's
     * "Koppla bort" (photo deleted, every pet and contact field cleared), so the next owner can
     * activate it and nothing of the old owner is kept. Only the tag's own owner may do this
     * (admins have their own button on the admin page). A pet marked as lost can't be
     * disconnected: the owner must turn Lost off first (PetLostException).
     */
    public void disconnectOwn(String code, AppUser user) {
        Pet pet = getEditable(code, user);
        if (!isOwner(pet, user)) {
            throw new AccessDeniedException("Only the owner can disconnect a tag");
        }
        if (pet.isLost()) {
            throw new PetLostException();
        }
        eraseOwnerData(pet);
    }

    /** True if this user is the tag's own owner (not just an admin who may edit it). */
    public boolean isOwner(Pet pet, AppUser user) {
        return user != null && pet.getOwner() != null && pet.getOwner().getId().equals(user.getId());
    }

    /**
     * Unlinks every tag of this owner and clears their pet and contact details and photos
     * (see eraseOwnerData). Used when an admin removes a user, when an owner deletes their
     * account, and by RetentionJobs. Flushed at once, so no tag points at the user any more
     * if the user row is deleted next.
     */
    public void eraseOwnerDataOfAllPets(AppUser owner) {
        for (Pet pet : pets.findByOwnerOrderByPetNameAsc(owner)) {
            eraseOwnerData(pet);
        }
        pets.flush();
    }

    /** Deletes the tag's photo and unlinks it, clearing every pet and contact field. */
    private void eraseOwnerData(Pet pet) {
        photos.deleteById(pet.getCode()); // does nothing if there is no photo
        pet.eraseOwnerData();
    }

    /**
     * Takes a tag out of use. It is never deleted: scanning it shows "no longer in use"
     * and its code can't be created again.
     * Throws OptimisticLockingFailureException if the tag changed since the admin page was shown.
     */
    public void retire(String code, Long version) {
        Pet pet = get(code);
        VersionCheck.check(version, pet.getVersion());
        pet.retire();
        photos.deleteById(pet.getCode());
    }

    private String newUniqueCode() {
        String code;
        do {
            StringBuilder sb = new StringBuilder(CODE_LENGTH);
            for (int i = 0; i < CODE_LENGTH; i++) {
                sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
            }
            code = sb.toString();
        } while (pets.existsById(code));
        return code;
    }
}
