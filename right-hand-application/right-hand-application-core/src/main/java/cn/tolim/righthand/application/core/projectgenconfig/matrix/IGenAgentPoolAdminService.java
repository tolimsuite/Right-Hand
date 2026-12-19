package cn.tolim.righthand.application.core.projectgenconfig.matrix;

import cn.tolim.righthand.application.core.projectgenconfig.matrix.dto.GenPoolSaveCellRequest;
import cn.tolim.righthand.application.core.projectgenconfig.matrix.vo.GenPoolCellVO;
import cn.tolim.righthand.application.core.projectgenconfig.matrix.vo.GenPoolOptionsVO;
import java.util.List;

public interface IGenAgentPoolAdminService {

    GenPoolOptionsVO getOptions(String bizCategoryCode);

    List<GenPoolCellVO> listMatrix(String step);

    void saveCell(GenPoolSaveCellRequest request, String operator);

    void deleteCell(String step, String bizCategoryCode, String creationMode, String scriptType, String operator);
}
