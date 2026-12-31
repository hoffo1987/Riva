package io.github.hoffo1987.riva;

import android.annotation.TargetApi;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.os.PersistableBundle;

/** Android 14 and later: a data transfer the person started, visible in the system's own list. */
@TargetApi(34)
public final class EngineJob extends JobService {
    private static final int ID = 30;
    private Keeper hold;

    private final class Keeper implements Engine.Keeper {
        final JobParameters params;
        Keeper(JobParameters params) { this.params = params; }
        // The job already holds the processor.
        @Override public void working(boolean on) {}
        @Override public void done() {
            if (hold == this) hold = null;
            jobFinished(params, false);
        }
    }

    /** Files of this phone need no network, and a job that waits for one would leave them half done. */
    static boolean start(Context c, boolean network, boolean wifi) {
        int type = !network ? JobInfo.NETWORK_TYPE_NONE : wifi ? JobInfo.NETWORK_TYPE_UNMETERED : JobInfo.NETWORK_TYPE_ANY;
        // An expedited job is shorter. It is what the system still accepts when the app is no longer in front, and without a network.
        // Those are counted too: past the limit an ordinary one still comes, only later.
        return network && schedule(c, 2, type) || schedule(c, 1, type) || schedule(c, 0, type);
    }

    private static boolean schedule(Context c, int rank, int network) {
        // It can come back in a new process, which would not know what it was asked for.
        PersistableBundle asked = new PersistableBundle();
        asked.putInt("network", network);
        JobInfo.Builder job = new JobInfo.Builder(ID, new ComponentName(c, EngineJob.class)).setRequiredNetworkType(network).setExtras(asked);
        if (rank == 2) job.setUserInitiated(true); else if (rank == 1) job.setExpedited(true);
        try { return c.getSystemService(JobScheduler.class).schedule(job.build()) == JobScheduler.RESULT_SUCCESS; }
        catch (RuntimeException refused) { return false; }
    }

    static void cancel(Context c) { c.getSystemService(JobScheduler.class).cancel(ID); }

    @Override public boolean onStartJob(JobParameters params) {
        Engine engine = Engine.get(this);
        setNotification(params, Notices.ONGOING, engine.notice(), JOB_END_NOTIFICATION_POLICY_REMOVE);
        Keeper next = new Keeper(params);
        if (!engine.keep(next, params.getExtras().getInt("network") == JobInfo.NETWORK_TYPE_UNMETERED)) return false;
        hold = next;
        return true;
    }

    /** The downloads use the default network of the phone and resume by themselves when it changes. */
    @Override public void onNetworkChanged(JobParameters params) {}

    @Override public boolean onStopJob(JobParameters params) {
        Keeper last = hold;
        hold = null;
        return last != null && Engine.get(this).stopped(last, true, params.getStopReason() != JobParameters.STOP_REASON_USER);
    }
}
