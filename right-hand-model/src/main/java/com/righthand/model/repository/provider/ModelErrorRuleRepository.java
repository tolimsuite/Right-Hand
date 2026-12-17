package com.righthand.model.repository.provider;

import com.righthand.model.entity.provider.ModelErrorRuleEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ModelErrorRuleRepository extends JpaRepository<ModelErrorRuleEntity, Long>, JpaSpecificationExecutor<ModelErrorRuleEntity> {
    List<ModelErrorRuleEntity> findByEnabledTrueOrderByPriorityAscIdAsc();
    List<ModelErrorRuleEntity> findByErrorCodeAndEnabledTrueOrderByPriorityAscIdAsc(String errorCode);
    List<ModelErrorRuleEntity> findByErrorCodeOrderByPriorityAscIdAsc(String errorCode);
}
