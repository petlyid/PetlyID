package se.petly.petlyid;

import org.springframework.dao.OptimisticLockingFailureException;

import java.util.Objects;

/**
 * The version sent back by a form must match the database. @Version alone only catches
 * changes during this request; this also catches changes made while the page was open.
 * Used for pets (PetService) and users (UserAdminService).
 */
public final class VersionCheck {

    private VersionCheck() {
    }

    /** Throws OptimisticLockingFailureException if someone saved the row after the form was shown. */
    public static void check(Long fromForm, Long current) {
        if (!Objects.equals(fromForm, current)) {
            throw new OptimisticLockingFailureException("Stale version " + fromForm + ", current is " + current);
        }
    }
}
