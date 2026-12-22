package com.orderapp.validation;

import java.util.regex.Pattern;

public final class CustomerFields {

    public static final String PHONE = "^(?:\\+|00)?(?=(?:[(). -]*[0-9]){7,15}[(). -]*$)[0-9(][0-9(). -]*$";
    public static final String PHONE_MESSAGE = "must contain 7 to 15 digits, with an optional international prefix";
    private static final Pattern EDGE_WHITESPACE =
            Pattern.compile("^[\\p{javaWhitespace}\\p{Z}\\x{85}]+|[\\p{javaWhitespace}\\p{Z}\\x{85}]+$");

    private CustomerFields() {
    }

    public static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String result = EDGE_WHITESPACE.matcher(value).replaceAll("");
        return result.isEmpty() ? null : result;
    }
}
