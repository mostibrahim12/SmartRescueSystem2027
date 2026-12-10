/**
 * Logic tier - input rules shared by the use cases.
 * Each method returns the cleaned value or throws IllegalArgumentException
 * with a message the GUI can show as it is.
 */
public final class InputValidator {

    public static final int MAX_NAME = 50;
    public static final int MAX_LOCATION = 100;
    public static final int MAX_DESCRIPTION = 300;

    private InputValidator() {
    }

    /** 2-50 characters: letters (any language), spaces, '.', '-' and apostrophes. */
    public static String name(String text, String field) {
        String s = clean(text);
        if (s.isEmpty()) {
            throw new IllegalArgumentException(field + " is required.");
        }
        if (s.length() < 2 || s.length() > MAX_NAME) {
            throw new IllegalArgumentException(field + " must be 2 to " + MAX_NAME + " characters.");
        }
        boolean hasLetter = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isLetter(c)) {
                hasLetter = true;
            } else if (c != ' ' && c != '.' && c != '-' && c != '\'') {
                throw new IllegalArgumentException(field
                        + " can only contain letters, spaces, dots, hyphens and apostrophes.");
            }
        }
        if (!hasLetter) {
            throw new IllegalArgumentException(field + " must contain letters.");
        }
        return s.replaceAll("\\s+", " ");
    }

    /**
     * Optional phone number. Empty is allowed; otherwise 8-15 digits with an optional
     * leading '+'. Spaces and dashes are removed.
     */
    public static String phone(String text) {
        String s = clean(text).replace(" ", "").replace("-", "");
        if (s.isEmpty()) {
            return "";
        }
        String digits = s.startsWith("+") ? s.substring(1) : s;
        if (digits.length() < 8 || digits.length() > 15) {
            throw new IllegalArgumentException("Phone number must have 8 to 15 digits (a leading + is allowed).");
        }
        for (int i = 0; i < digits.length(); i++) {
            char c = digits.charAt(i);
            if (c < '0' || c > '9') {
                throw new IllegalArgumentException("Phone number can only contain digits (and a leading +).");
            }
        }
        return s;
    }

    /** Required free text with a minimum and maximum length that must contain a letter. */
    public static String text(String text, String field, int min, int max) {
        String s = clean(text);
        if (s.isEmpty()) {
            throw new IllegalArgumentException(field + " is required.");
        }
        if (s.length() < min || s.length() > max) {
            throw new IllegalArgumentException(field + " must be " + min + " to " + max + " characters.");
        }
        for (int i = 0; i < s.length(); i++) {
            if (Character.isLetter(s.charAt(i))) {
                return s;
            }
        }
        throw new IllegalArgumentException(field + " must contain words, not only numbers or symbols.");
    }

    private static String clean(String text) {
        return text == null ? "" : text.trim();
    }
}
