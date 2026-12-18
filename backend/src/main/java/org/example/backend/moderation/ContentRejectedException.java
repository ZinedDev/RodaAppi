package org.example.backend.moderation;

/**
 * Ein Text eines Events wurde abgelehnt.
 * field: welches Feld (eventTitle, eventDescription, street, specifics), rule: welche Regel.
 */
public class ContentRejectedException extends RuntimeException {

    public enum Rule { WORDS, LINKS, CONTACT_IN_TITLE, SHOUTING, REPEATED_CHARACTERS }

    private final String field;
    private final Rule rule;

    public ContentRejectedException(String field, Rule rule) {
        super("content rejected in " + field + ": " + rule);
        this.field = field;
        this.rule = rule;
    }

    public String field() {
        return field;
    }

    public Rule rule() {
        return rule;
    }
}
