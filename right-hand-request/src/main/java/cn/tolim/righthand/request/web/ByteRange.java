package cn.tolim.righthand.request.web;

record ByteRange(long start, long end) {

    private static final String BYTES_PREFIX = "bytes=";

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
        return (int) Math.min(end - start + 1, Integer.MAX_VALUE);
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
            return new ByteRange(Math.max(0, total - suffix), total - 1);
        }
        long start = Long.parseLong(startText);
        long end = endText.isEmpty() ? total - 1 : Long.parseLong(endText);
        if (start < 0 || start > end || start >= total) {
            throw new RangeNotSatisfiableException();
        }
        return new ByteRange(start, Math.min(end, total - 1));
    }
}
