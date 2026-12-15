package com.medexa.common.validation;

import com.medexa.common.exception.BusinessRuleException;
import java.util.Locale;
import java.util.Set;

/**
 * Rejects placeholder, demo, local, or disposable email addresses so only real emails can register or be saved.
 */
public final class RealEmailValidator {

    private static final Set<String> BLOCKED_TLDS = Set.of(
            ".local",
            ".localhost",
            ".invalid",
            ".test",
            ".internal",
            ".example",
            ".arpa"
    );

    private static final Set<String> BLOCKED_DOMAINS = Set.of(
            "localhost",
            "example.com",
            "example.org",
            "example.net",
            "example.edu",
            "test.com",
            "test.org",
            "test.net",
            "demo.com",
            "demo.in",
            "fake.com",
            "dummy.com",
            "sample.com",
            "placeholder.com",
            "mailinator.com",
            "tempmail.com",
            "yopmail.com",
            "guerrillamail.com",
            "10minutemail.com",
            "trashmail.com"
    );

    private static final Set<String> BLOCKED_EXACT_LOCAL_PARTS = Set.of(
            "demo",
            "fake",
            "dummy",
            "sample",
            "test"
    );

    private RealEmailValidator() {
    }

    public static void assertRealEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new BusinessRuleException("Please provide a valid email address.");
        }
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        int atIndex = normalized.lastIndexOf('@');
        if (atIndex <= 0 || atIndex >= normalized.length() - 1) {
            throw new BusinessRuleException("Please provide a valid email address.");
        }

        String localPart = normalized.substring(0, atIndex);
        String domain = normalized.substring(atIndex + 1);

        if (!domain.contains(".") || domain.endsWith(".")) {
            throw new BusinessRuleException("Demo or invalid email domains are not allowed. Please use a real email address.");
        }

        for (String blockedTld : BLOCKED_TLDS) {
            if (domain.endsWith(blockedTld)) {
                throw new BusinessRuleException("Demo or local email addresses are not allowed. Please use a real email address.");
            }
        }

        if (BLOCKED_DOMAINS.contains(domain) || domain.startsWith("demo.") || domain.startsWith("fake.")) {
            throw new BusinessRuleException("Demo or disposable email addresses are not allowed. Please use a real email address.");
        }

        if (localPart.startsWith("smoke-") || BLOCKED_EXACT_LOCAL_PARTS.contains(localPart)) {
            throw new BusinessRuleException("Demo or test email addresses are not allowed. Please use a real email address.");
        }
    }
}
