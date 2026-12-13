package se.petly.petlyid.pet;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** A tag whose pet is marked as lost can't be disconnected: the owner turns Lost off first. */
public class PetLostException extends ResponseStatusException {
    public PetLostException() {
        super(HttpStatus.CONFLICT, "Turn off Lost before disconnecting the tag");
    }
}
