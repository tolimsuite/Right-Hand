package cn.tolim.righthand.application.core.domain.dto;

import java.io.Serial;
import java.io.Serializable;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MediaGenRespDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private Long recordId;

    private String taskId;

    private String status;
}
