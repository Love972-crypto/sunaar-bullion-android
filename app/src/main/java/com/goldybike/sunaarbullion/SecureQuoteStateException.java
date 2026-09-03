package com.goldybike.sunaarbullion;

final class SecureQuoteStateException extends Exception {
    SecureQuoteStateException(Throwable cause) {
        super("Secure quote state unavailable", cause);
    }
}
