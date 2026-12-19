package cn.tolim.righthand.application.core.discovery.vo;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class DiscoveryPageResult<T> {
    private long total;
    private List<T> data;
}
