package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.platform.domain.RightHandAudioRecord;
import cn.tolim.righthand.application.core.platform.service.IRightHandAudioRecordService;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.poi.ExcelUtil;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.page.TableDataInfo;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/audiorecord")
public class RightHandAudioRecordController extends BaseController {
    @Autowired
    private IRightHandAudioRecordService rightHandAudioRecordService;

    @PreAuthorize("@ss.hasPermi('right-hand:audiorecord:list')")
    @GetMapping("/list")
    public TableDataInfo list(RightHandAudioRecord rightHandAudioRecord) {
        startPage();
        List<RightHandAudioRecord> list =
                rightHandAudioRecordService.selectRightHandAudioRecordList(rightHandAudioRecord);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:audiorecord:export')")
    @Log(title = "分镜配音业务记录", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, RightHandAudioRecord rightHandAudioRecord) {
        List<RightHandAudioRecord> list =
                rightHandAudioRecordService.selectRightHandAudioRecordList(rightHandAudioRecord);
        ExcelUtil<RightHandAudioRecord> util = new ExcelUtil<RightHandAudioRecord>(RightHandAudioRecord.class);
        util.exportExcel(response, list, "分镜配音业务记录");
    }

    @PreAuthorize("@ss.hasPermi('right-hand:audiorecord:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        return success(rightHandAudioRecordService.selectRightHandAudioRecordById(id));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:audiorecord:add')")
    @Log(title = "分镜配音业务记录", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody RightHandAudioRecord rightHandAudioRecord) {
        return AjaxResult.error(
                403, Messages.get("message.mgt.platform.controller.right_hand_audio_record_controller.1"));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:audiorecord:edit')")
    @Log(title = "分镜配音业务记录", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody RightHandAudioRecord rightHandAudioRecord) {
        return AjaxResult.error(
                403, Messages.get("message.mgt.platform.controller.right_hand_audio_record_controller.2"));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:audiorecord:remove')")
    @Log(title = "分镜配音业务记录", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids) {
        return AjaxResult.error(
                403, Messages.get("message.mgt.platform.controller.right_hand_audio_record_controller.3"));
    }
}
