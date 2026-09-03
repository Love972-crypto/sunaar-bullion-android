package com.goldybike.sunaarbullion;

import android.content.Context;

import androidx.work.BackoffPolicy;
import androidx.work.Constraints;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;

import java.util.concurrent.TimeUnit;

public final class DeliveryScheduler {
    private static final String UNIQUE_WORK = "sunaar-secure-ordered-outbox";

    private DeliveryScheduler() {}

    public static void enqueue(Context context) {
        enqueueAfter(context, 0);
    }

    public static void enqueueAfter(Context context, long delayMs) {
        Constraints constraints = new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();
        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(DeliveryWorker.class)
                .setConstraints(constraints)
                .setInitialDelay(Math.max(0, delayMs), TimeUnit.MILLISECONDS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build();
        WorkManager.getInstance(context.getApplicationContext())
                .enqueueUniqueWork(UNIQUE_WORK, ExistingWorkPolicy.REPLACE, request);
    }
}
