package cn.tolim.righthand.application.core.storyboard.service;

import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.common.vo.BatchOperationResultVO;
import cn.tolim.righthand.application.core.storyboard.dto.DeleteGenRecordRequest;
import cn.tolim.righthand.application.core.storyboard.dto.GenRecordDetailRequest;
import cn.tolim.righthand.application.core.storyboard.dto.GenRecordListRequest;
import cn.tolim.righthand.application.core.storyboard.dto.GenerateAudioRequest;
import cn.tolim.righthand.application.core.storyboard.dto.GenerateMediaRequest;
import cn.tolim.righthand.application.core.storyboard.dto.SetFinalImageRequest;
import cn.tolim.righthand.application.core.storyboard.dto.SetFinalSelectionRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardCreateRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardDeleteRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardDetailRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardGenRecordListRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardListRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardSaveRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardSortRequest;
import cn.tolim.righthand.application.core.storyboard.dto.UploadStoryboardImageRequest;
import cn.tolim.righthand.application.core.storyboard.vo.AudioTaskVO;
import cn.tolim.righthand.application.core.storyboard.vo.GenRecordVO;
import cn.tolim.righthand.application.core.storyboard.vo.StoryboardVO;
import java.util.List;

public interface IStoryboardWorkbenchService {

    cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest prepareVideoSoundtrack(
            cn.tolim.righthand.application.core.storyboard.dto.StoryboardSoundtrackRequest input, Long userId);

    List<StoryboardVO> listStoryboards(StoryboardListRequest request, Long userId);

    StoryboardVO getStoryboardDetail(StoryboardDetailRequest request, Long userId);

    StoryboardVO createStoryboard(StoryboardCreateRequest request, Long userId);

    int deleteStoryboard(StoryboardDeleteRequest request, Long userId);

    void sortStoryboards(StoryboardSortRequest request, Long userId);

    void saveStoryboard(StoryboardSaveRequest request, Long userId);

    GenRecordVO generateMedia(GenerateMediaRequest request, Long userId);

    AudioTaskVO generateAudio(GenerateAudioRequest request, Long userId);

    AudioTaskVO generateAudioForParent(GenerateAudioRequest request, Long userId, Long parentTaskId);

    AudioTaskVO generateAudioForParent(
            GenerateAudioRequest request, Long userId, Long parentTaskId, String parentExecutionTraceId);

    BillingQuoteVO quoteAudio(GenerateAudioRequest request, Long userId);

    AudioTaskVO queryAudioTask(Long taskId, Long userId);

    void setFinalSelection(SetFinalSelectionRequest request, Long userId);

    List<GenRecordVO> listGenRecords(GenRecordListRequest request, Long userId);

    GenRecordVO getGenRecordDetail(GenRecordDetailRequest request, Long userId);

    List<GenRecordVO> listGenRecordsByStoryboard(StoryboardGenRecordListRequest request, Long userId);

    GenRecordVO uploadStoryboardImage(UploadStoryboardImageRequest request, Long userId);

    void deleteGenRecord(DeleteGenRecordRequest request, Long userId);

    void unsetFinalImage(SetFinalImageRequest request, Long userId);

    void unsetFinalVideo(SetFinalImageRequest request, Long userId);

    BatchOperationResultVO setFinalImageBatch(
            Long projectId, Long episodeId, List<SetFinalImageRequest.Item> items, Long userId);

    BatchOperationResultVO setFinalVideoBatch(
            Long projectId, Long episodeId, List<SetFinalImageRequest.Item> items, Long userId);

    BatchOperationResultVO unsetFinalImageBatch(
            Long projectId, Long episodeId, List<SetFinalImageRequest.Item> items, Long userId);

    BatchOperationResultVO unsetFinalVideoBatch(
            Long projectId, Long episodeId, List<SetFinalImageRequest.Item> items, Long userId);
}
