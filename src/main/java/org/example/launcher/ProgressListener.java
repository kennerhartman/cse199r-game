package org.example.launcher;

/** Receives progress from long-running launcher work (downloading, installing). */
public interface ProgressListener {
    ProgressListener NONE = new ProgressListener() {
        @Override
        public void status(String message) {
        }

        @Override
        public void progress(long done, long total) {
        }
    };

    /** A new step has started, e.g. "Installing game files...". */
    void status(String message);

    /** Progress within the current step; {@code total <= 0} means unknown. */
    void progress(long done, long total);
}
