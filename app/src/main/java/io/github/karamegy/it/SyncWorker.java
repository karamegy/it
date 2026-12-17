package io.github.karamegy.it;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Source;

import java.util.concurrent.TimeUnit;

public class SyncWorker extends Worker {

    public SyncWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        try {
            Tasks.await(
                    FirebaseFirestore.getInstance()
                            .collection("services")
                            .limit(100)
                            .get(Source.SERVER),
                    25, TimeUnit.SECONDS
            );
            return Result.success();
        } catch (Exception e) {
            return Result.retry();
        }
    }
}
