package cn.tolim.righthand.communal.retry;

import java.time.Duration;

public interface BackoffPolicy {

    Duration delay(int attempt);
}
