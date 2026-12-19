package cn.tolim.righthand.application.core.platform.domain.media;

import lombok.Data;

@Data
public class MediaAdmissionSnapshot {
    private Long globalActive;
    private Long userActive;
    private Long modelActive;
    private Long providerActive;
    private Long globalUncertain;
    private Long userUncertain;
    private Long modelUncertain;
    private Long providerUncertain;
    private Long ownUncertain;
}
