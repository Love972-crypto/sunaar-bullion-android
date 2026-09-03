package com.goldybike.sunaarbullion;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.util.List;

public final class DeliveryWorker extends Worker {
    public DeliveryWorker(@NonNull Context context, @NonNull WorkerParameters parameters) {
        super(context, parameters);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();
        OutboxStore outbox = new OutboxStore(context);
        SessionStore sessions = new SessionStore(context);
        VendorSession session;
        try {
            session = sessions.get();
        } catch (IllegalStateException corruptSession) {
            return Result.failure();
        }
        if (session == null || !session.isUsable()) return Result.success();

        NetworkClient client = new NetworkClient();
        RejectedEventStore rejectedEvents = new RejectedEventStore(context);
        List<OutboxItem> ordered = outbox.ordered();
        for (OutboxItem item : ordered) {
            if (!session.vendorId.equals(item.vendorId())) return Result.success();
            long now = System.currentTimeMillis();
            if (item.nextAttemptAt > now) {
                DeliveryScheduler.enqueueAfter(context, item.nextAttemptAt - now);
                return Result.success();
            }
            try {
                NetworkClient.Response response = client.post(
                        AppConstants.EVENT_ENDPOINT, item.requestBody(), session.token);
                DeliveryPolicy.Action action = DeliveryPolicy.classify(
                        response.status, response.data, item.eventId());
                if (action == DeliveryPolicy.Action.ACK) {
                    outbox.remove(item.eventId());
                    continue;
                }
                if (action == DeliveryPolicy.Action.TERMINAL_REJECT) {
                    rejectedEvents.add(item, response.status, response.data, "Collector rejected event");
                    outbox.remove(item.eventId());
                    continue;
                }
                if (action == DeliveryPolicy.Action.SEQUENCE_CONFLICT) {
                    rejectedEvents.add(item, response.status, response.data,
                            "Sequence conflict requires secure re-pairing");
                    outbox.remove(item.eventId());
                    sessions.markExpired();
                    return Result.success();
                }
                if (action == DeliveryPolicy.Action.AUTH_REQUIRED) {
                    sessions.markExpired();
                    return Result.success();
                }
                scheduleRetry(context, outbox, item,
                        response.data.optString("message", "Collector did not acknowledge this exact event"));
                return Result.success();
            } catch (Exception error) {
                try {
                    scheduleRetry(context, outbox, item,
                            error.getMessage() == null ? "Network error" : error.getMessage());
                } catch (Exception ignored) {
                    return Result.retry();
                }
                return Result.success();
            }
        }
        return Result.success();
    }

    private static void scheduleRetry(
            Context context,
            OutboxStore outbox,
            OutboxItem item,
            String message
    ) throws Exception {
        OutboxItem retry = item.retry(message, System.currentTimeMillis());
        outbox.replace(retry);
        DeliveryScheduler.enqueueAfter(context,
                Math.max(0, retry.nextAttemptAt - System.currentTimeMillis()));
    }
}
