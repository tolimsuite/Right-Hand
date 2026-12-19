package cn.tolim.righthand.application.core.service;

import cn.tolim.righthand.application.core.domain.dto.ImageGenReqDTO;
import cn.tolim.righthand.application.core.domain.dto.MediaGenRespDTO;
import cn.tolim.righthand.application.core.domain.dto.TextGenReqDTO;
import cn.tolim.righthand.application.core.domain.dto.VideoGenReqDTO;

public interface IMediaGenerationBizService {

    MediaGenRespDTO generateText(TextGenReqDTO dto);

    MediaGenRespDTO generateImage(ImageGenReqDTO dto);

    MediaGenRespDTO generateVideo(VideoGenReqDTO dto);
}
