package io.github.hoffo1987.riva;

import android.app.Activity;
import android.os.Build;
import android.window.BackEvent;
import android.window.OnBackAnimationCallback;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
import androidx.annotation.RequiresApi;
import java.util.ArrayList;
import java.util.List;

/** Back button and predictive back gesture over one stack of things that can be closed. */
final class Back {
    interface Step {
        void back();
        /** 0..1 while the finger is still down, Android 14 and later. */
        default void progress(float amount, boolean fromLeft) {}
        default void cancel() {}
    }

    private final Activity a;
    private final List<Step> stack = new ArrayList<>();
    private Object callback;

    Back(Activity a) { this.a = a; }

    void push(Step s) {
        stack.remove(s);
        stack.add(s);
        sync();
    }
    void remove(Step s) {
        stack.remove(s);
        sync();
    }
    /** For Android 12 and earlier, from Activity.onBackPressed. False when nothing is open. */
    boolean pop() {
        if (stack.isEmpty()) return false;
        top().back();
        return true;
    }
    private Step top() { return stack.isEmpty() ? null : stack.get(stack.size() - 1); }

    /** Registered only while something can be closed, so the system can animate leaving the app. */
    private void sync() {
        if (Build.VERSION.SDK_INT < 33) return;
        boolean wanted = !stack.isEmpty();
        if (wanted == (callback != null)) return;
        if (wanted) callback = Modern.register(a, this);
        else {
            Modern.unregister(a, callback);
            callback = null;
        }
    }

    @RequiresApi(33) private static final class Modern {
        static Object register(Activity a, Back owner) {
            OnBackInvokedCallback c = Build.VERSION.SDK_INT >= 34 ? Gesture.make(owner) : owner::pop;
            a.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, c);
            return c;
        }
        static void unregister(Activity a, Object c) {
            a.getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback((OnBackInvokedCallback) c);
        }
    }
    @RequiresApi(34) private static final class Gesture {
        static OnBackInvokedCallback make(Back owner) {
            return new OnBackAnimationCallback() {
                private Step held;
                @Override public void onBackStarted(BackEvent e) { held = owner.top(); }
                @Override public void onBackProgressed(BackEvent e) {
                    if (held != null) held.progress(e.getProgress(), e.getSwipeEdge() == BackEvent.EDGE_LEFT);
                }
                @Override public void onBackCancelled() {
                    if (held != null) held.cancel();
                    held = null;
                }
                @Override public void onBackInvoked() {
                    // What the finger was closing may have closed by itself: the next one is not to blame.
                    boolean gone = held != null && !owner.stack.contains(held);
                    held = null;
                    if (!gone) owner.pop();
                }
            };
        }
    }
}
