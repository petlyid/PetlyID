package se.petly.petlyid.pet;

/**
 * The kinds of pet an owner can choose. Stored by name (DOG, CAT, ...) in pet.species.
 * Each one has a cartoon character on the tag page; OTHER shows a grey silhouette with a question mark, so it looks like no animal in particular; the owner can name the animal themselves.
 */
public enum Species {
    DOG,
    CAT,
    HORSE,
    OTHER;

    /** Key of the name shown in the dropdown and on the tag page (messages.properties: species.DOG=Hund). */
    public String getMessageKey() {
        return "species." + name();
    }

    /** File name (without .svg) of the character picture in static/images/pets. */
    public String getCharacter() {
        return this == OTHER ? "other" : name().toLowerCase(java.util.Locale.ROOT);
    }
}
