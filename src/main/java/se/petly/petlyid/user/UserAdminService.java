package se.petly.petlyid.user;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import se.petly.petlyid.VersionCheck;
import se.petly.petlyid.pet.PetService;
import se.petly.petlyid.security.LoginAttemptService;
import se.petly.petlyid.security.UserSessions;

import java.util.UUID;

/**
 * Admin actions on users. An admin can never change or remove their own account,
 * which guarantees there is always at least one admin left.
 */
@Service
@Transactional
public class UserAdminService {

    private final AppUserRepository users;
    private final PetService petService;
    private final PasswordEncoder encoder;
    private final LoginAttemptService loginAttempts;
    private final UserSessions sessions;

    public UserAdminService(AppUserRepository users, PetService petService,
                            PasswordEncoder encoder, LoginAttemptService loginAttempts,
                            UserSessions sessions) {
        this.users = users;
        this.petService = petService;
        this.encoder = encoder;
        this.loginAttempts = loginAttempts;
        this.sessions = sessions;
    }

    /** Throws OptimisticLockingFailureException if the user changed since the admin page was shown. */
    public void changeRole(UUID userId, Role role, Long version, AppUser actingAdmin) {
        AppUser user = find(userId);
        if (user.getId().equals(actingAdmin.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You can't change your own role");
        }
        VersionCheck.check(version, user.getVersion());
        user.setRole(role);
        // The old role is saved in their login session: sign them out so the new one applies now
        sessions.signOutEverywhere(user.getEmail());
    }

    /**
     * Disables the account: they can't log in any more and their tags become
     * "not activated" again, with the pet and contact details and photos cleared so whoever
     * activates a tag next sees nothing of this user. The user row is kept, never deleted.
     */
    public void disable(UUID userId, Long version, AppUser actingAdmin) {
        AppUser user = find(userId);
        if (user.getId().equals(actingAdmin.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You can't remove yourself");
        }
        VersionCheck.check(version, user.getVersion());
        petService.eraseOwnerDataOfAllPets(user);
        user.disable();
        sessions.signOutEverywhere(user.getEmail());
    }

    /**
     * Gives the user a new random temporary password and returns it in plain text, so the
     * admin can pass it on. Only the hash is stored. The user must change it at their next
     * login. An admin can't reset their own password this way (they use Profile).
     */
    public String resetPassword(UUID userId, Long version, AppUser actingAdmin) {
        AppUser user = find(userId);
        if (user.getId().equals(actingAdmin.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "You can't reset your own password here, use Profile");
        }
        if (!user.isEnabled()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That user has been removed");
        }
        VersionCheck.check(version, user.getVersion());
        String temporary = TemporaryPasswords.generate();
        user.resetToTemporaryPassword(encoder.encode(temporary));
        // A locked-out owner (too many wrong attempts) can log in with it straight away
        loginAttempts.clear(user.getEmail());
        // Whoever is logged in as them now (maybe the reason for the reset) is signed out
        sessions.signOutEverywhere(user.getEmail());
        return temporary;
    }

    /** Users are looked up by their public id, the one in admin links. */
    private AppUser find(UUID publicId) {
        return users.findByPublicId(publicId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }
}
