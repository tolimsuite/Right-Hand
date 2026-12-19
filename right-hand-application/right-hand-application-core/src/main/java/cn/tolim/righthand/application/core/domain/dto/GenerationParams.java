package cn.tolim.righthand.application.core.domain.dto;

import java.io.Serial;
import java.io.Serializable;
import lombok.Data;

@Data
public class GenerationParams implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private String sceneIds;

    private String characterIds;

    private String propIds;

    private String poseIds;

    private String expressionIds;

    private String effectIds;

    private String sketchIds;
    private String shotSize;

    private String cameraAngle;

    private String focalLength;

    private String colorTone;

    private String lighting;

    private String exposureBlur;
    private String imagePrompt;

    private String videoPrompt;
    private String cameraMovement;

    private String shootingTechnique;
}
