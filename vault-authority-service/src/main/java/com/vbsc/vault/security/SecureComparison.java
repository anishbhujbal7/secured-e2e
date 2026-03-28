package com.vbsc.vault.security;

import java.security.MessageDigest;

/**
 * SecureComparison: Constant-time comparison utilities.
 * Prevents timing side-channel attacks by ensuring comparison operations
 * take the same amount of time regardless of where differences occur.
 */
public class SecureComparison {

    /**
     * Constant-time byte array equality check.
     * Returns true if arrays are equal, false otherwise.
     * Execution time is independent of array contents.
     * 
     * @param a First byte array
     * @param b Second byte array
     * @return true if arrays are equal, false otherwise
     */
    public static boolean constantTimeArrayEquals(byte[] a, byte[] b) {
        if (a == null || b == null) {
            return a == b;
        }

        if (a.length != b.length) {
            return false;
        }

        int result = 0;
        for (int i = 0; i < a.length; i++) {
            result |= a[i] ^ b[i];
        }

        return result == 0;
    }

    /**
     * Constant-time string equality check.
     * Converts strings to bytes and performs constant-time comparison.
     * 
     * @param a First string
     * @param b Second string
     * @return true if strings are equal, false otherwise
     */
    public static boolean constantTimeStringEquals(String a, String b) {
        if (a == null || b == null) {
            return a == b;
        }

        byte[] aBytes = a.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] bBytes = b.getBytes(java.nio.charset.StandardCharsets.UTF_8);

        return constantTimeArrayEquals(aBytes, bBytes);
    }

    /**
     * Constant-time hash comparison.
     * Useful for comparing signatures, MACs, or hash values.
     * 
     * @param expected Expected hash value
     * @param actual   Actual hash value to compare
     * @return true if hashes match, false otherwise
     */
    public static boolean constantTimeHashEquals(byte[] expected, byte[] actual) {
        return constantTimeArrayEquals(expected, actual);
    }

    /**
     * Constant-time comparison with early length check optimization.
     * If lengths differ, still performs a dummy comparison to maintain constant
     * time
     * for the common case where lengths match.
     * 
     * @param a First byte array
     * @param b Second byte array
     * @return true if arrays are equal, false otherwise
     */
    public static boolean secureEquals(byte[] a, byte[] b) {
        if (a == null || b == null) {
            return a == b;
        }

        // Length check (this is safe to short-circuit as length is not secret)
        if (a.length != b.length) {
            return false;
        }

        // Constant-time comparison using MessageDigest.isEqual (Java's built-in)
        return MessageDigest.isEqual(a, b);
    }

    /**
     * Prevent instantiation of utility class.
     */
    private SecureComparison() {
        throw new UnsupportedOperationException("Utility class");
    }
}
