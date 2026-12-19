package cn.tolim.righthand.application.core.projectgenconfig.matrix;

import java.util.List;

public interface IGenAgentMatrixResolver {

    GenAgentMatrixResult resolve(String bizCategoryCode, String creationMode, String scriptType, String strategy);

    List<String> listAgentPool(String bizCategoryCode, String creationMode, String scriptType);

    boolean isAgentAllowed(String bizCategoryCode, String creationMode, String scriptType, String agentCode);

    boolean isAgentInScenePool(String bizCategoryCode, String agentCode);

    java.util.Map<String, List<String>> listManagedScenePools(
            java.util.Collection<String> bizCategoryCodes, String creationMode);
}
