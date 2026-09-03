package com.goldybike.sunaarbullion;

final class QuoteHttpException extends Exception {
    enum Kind { AUTH, RETRYABLE, DEFINITIVE }

    final Kind kind;
    final int status;

    QuoteHttpException(Kind kind, int status, String message) {
        super(message);
        this.kind = kind;
        this.status = status;
    }
}
