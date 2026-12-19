package cn.tolim.righthand.application.core.asset.audio.service;

import cn.tolim.righthand.application.core.asset.audio.dto.ReferenceAudioDeleteRequest;
import cn.tolim.righthand.application.core.asset.audio.dto.ReferenceAudioListRequest;
import cn.tolim.righthand.application.core.asset.audio.dto.ReferenceAudioRenameRequest;
import cn.tolim.righthand.application.core.asset.audio.dto.ReferenceAudioUploadRequest;
import cn.tolim.righthand.application.core.asset.audio.vo.ReferenceAudioVO;
import com.baomidou.mybatisplus.core.metadata.IPage;
import org.springframework.web.multipart.MultipartFile;

public interface IReferenceAudioBusinessService {

    ReferenceAudioVO upload(ReferenceAudioUploadRequest request, Long userId);

    ReferenceAudioVO uploadFile(MultipartFile file, Long projectId, Long episodeId, Long userId);

    IPage<ReferenceAudioVO> list(ReferenceAudioListRequest request, Long userId);

    void rename(ReferenceAudioRenameRequest request, Long userId);

    void delete(ReferenceAudioDeleteRequest request, Long userId);
}
