package com.goldybike.sunaarbullion;

final class LiveProductTransportException extends Exception {
    LiveProductTransportException(Throwable cause) {
        super("Latest live products load nahi hue.", cause);
    }
}
