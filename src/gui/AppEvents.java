package gui;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Tiny notification hub: charts listen here so they redraw after new feedback is saved. */
final class AppEvents {

    private static final List<Runnable> FEEDBACK_LISTENERS = new CopyOnWriteArrayList<>();

    private AppEvents() {}

    static void onFeedbackChanged(Runnable r)       { FEEDBACK_LISTENERS.add(r); }
    static void removeFeedbackListener(Runnable r)  { FEEDBACK_LISTENERS.remove(r); }
    static void fireFeedbackChanged()               { for (Runnable r : FEEDBACK_LISTENERS) r.run(); }
}
