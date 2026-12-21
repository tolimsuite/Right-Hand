package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.platform.domain.RightHandGenRecord;
import cn.tolim.righthand.application.core.platform.service.IRightHandGenRecordService;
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
@RequestMapping(API_PATH + "/genrecord")
public class RightHandGenRecordController extends BaseController {
    @Autowired
    private IRightHandGenRecordService rightHandGenRecordService;

    @PreAuthorize("@ss.hasPermi('right-hand:genrecord:list')")
    @GetMapping("/list")
    public TableDataInfo list(RightHandGenRecord rightHandGenRecord) {
        startPage();
        List<RightHandGenRecord> list = rightHandGenRecordService.selectRightHandGenRecordList(rightHandGenRecord);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:genrecord:export')")
    @Log(title = "AI生图/生视频抽卡记录", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, RightHandGenRecord rightHandGenRecord) {
        List<RightHandGenRecord> list = rightHandGenRecordService.selectRightHandGenRecordList(rightHandGenRecord);
        ExcelUtil<RightHandGenRecord> util = new ExcelUtil<RightHandGenRecord>(RightHandGenRecord.class);
        util.exportExcel(response, list, "AI生图/生视频抽卡记录数据");
    }

    @PreAuthorize("@ss.hasPermi('right-hand:genrecord:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        return success(rightHandGenRecordService.selectRightHandGenRecordById(id));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:genrecord:add')")
    @Log(title = "AI生图/生视频抽卡记录", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody RightHandGenRecord rightHandGenRecord) {
        return AjaxResult.error(
                403, Messages.get("message.mgt.platform.controller.right_hand_gen_record_controller.1"));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:genrecord:edit')")
    @Log(title = "AI生图/生视频抽卡记录", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody RightHandGenRecord rightHandGenRecord) {
        return AjaxResult.error(
                403, Messages.get("message.mgt.platform.controller.right_hand_gen_record_controller.2"));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:genrecord:remove')")
    @Log(title = "AI生图/生视频抽卡记录", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids) {
        return AjaxResult.error(
                403, Messages.get("message.mgt.platform.controller.right_hand_gen_record_controller.3"));
    }
}
