package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.request.web.RangeNotSatisfiableException;

record ByteRange(long start, long end) {

    private static final String BYTES_PREFIX = "bytes=";
    private static final long MAX_DELIVERABLE_BYTES = Integer.MAX_VALUE;

    static ByteRange parse(String header, long total) {
        if (header == null || total <= 0
                || !header.regionMatches(true, 0, BYTES_PREFIX, 0, BYTES_PREFIX.length())
                || header.indexOf(',') >= 0) {
            throw new RangeNotSatisfiableException();
        }
        String spec = header.substring(BYTES_PREFIX.length()).trim();
        int dash = spec.indexOf('-');
        if (dash < 0) {
            throw new RangeNotSatisfiableException();
        }
        try {
            return parseBound(spec.substring(0, dash).trim(), spec.substring(dash + 1).trim(), total);
        } catch (NumberFormatException exception) {
            throw new RangeNotSatisfiableException();
        }
    }

    int length() {
        return (int) (end - start + 1);
    }

    String contentRange(long total) {
        return "bytes " + start + "-" + end + "/" + total;
    }

    private static ByteRange parseBound(String startText, String endText, long total) {
        if (startText.isEmpty()) {
            long suffix = Long.parseLong(endText);
            if (suffix <= 0) {
                throw new RangeNotSatisfiableException();
            }
            return deliverable(Math.max(0, total - suffix), total - 1);
        }
        long start = Long.parseLong(startText);
        long end = endText.isEmpty() ? total - 1 : Long.parseLong(endText);
        if (start < 0 || start > end || start >= total) {
            throw new RangeNotSatisfiableException();
        }
        return deliverable(start, Math.min(end, total - 1));
    }

    // A single response body cannot exceed one array, so the range is truncated to what is delivered.
    private static ByteRange deliverable(long start, long end) {
        return new ByteRange(start, Math.min(end, start + MAX_DELIVERABLE_BYTES - 1));
    }
}
