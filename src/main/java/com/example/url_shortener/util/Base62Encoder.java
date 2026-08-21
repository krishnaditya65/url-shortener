package com.example.url_shortener.util;

public final class Base62Encoder {

    private static final char[] BASE62_ALPHABET =
            "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ".toCharArray();
    private static final int BASE62_RADIX = BASE62_ALPHABET.length;

    private Base62Encoder() {
    }

    public static String encode(long numericValue) {
        if (numericValue < 0) {
            throw new IllegalArgumentException("Base62 encoding is only defined for non-negative values: " + numericValue);
        }
        if (numericValue == 0) {
            return String.valueOf(BASE62_ALPHABET[0]);
        }
        StringBuilder encoded = new StringBuilder();
        long remainingValue = numericValue;
        while (remainingValue > 0) {
            int digitIndex = (int) (remainingValue % BASE62_RADIX);
            encoded.append(BASE62_ALPHABET[digitIndex]);
            remainingValue /= BASE62_RADIX;
        }
        return encoded.reverse().toString();
    }

    public static long decode(String base62Value) {
        if (base62Value == null || base62Value.isEmpty()) {
            throw new IllegalArgumentException("Base62 value must not be null or empty");
        }
        long decodedValue = 0;
        for (char character : base62Value.toCharArray()) {
            int digitValue = characterDigitValue(character);
            decodedValue = Math.addExact(Math.multiplyExact(decodedValue, BASE62_RADIX), digitValue);
        }
        return decodedValue;
    }

    public static String padToLength(String base62Value, int targetLength) {
        if (base62Value.length() >= targetLength) {
            return base62Value;
        }
        char zeroCharacter = BASE62_ALPHABET[0];
        StringBuilder padded = new StringBuilder();
        for (int paddingIndex = 0; paddingIndex < targetLength - base62Value.length(); paddingIndex++) {
            padded.append(zeroCharacter);
        }
        return padded.append(base62Value).toString();
    }

    private static int characterDigitValue(char character) {
        if (character >= '0' && character <= '9') {
            return character - '0';
        }
        if (character >= 'a' && character <= 'z') {
            return character - 'a' + 10;
        }
        if (character >= 'A' && character <= 'Z') {
            return character - 'A' + 36;
        }
        throw new IllegalArgumentException("Character [" + character + "] is not part of the Base62 alphabet");
    }
}
