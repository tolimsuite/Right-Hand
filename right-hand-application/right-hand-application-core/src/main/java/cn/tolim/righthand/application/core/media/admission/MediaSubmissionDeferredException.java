package cn.tolim.righthand.application.core.media.admission;

public class MediaSubmissionDeferredException extends RuntimeException {
    public MediaSubmissionDeferredException() {
        super("MEDIA_SUBMISSION_DEFERRED_UNTIL_RESUME");
    }
}
