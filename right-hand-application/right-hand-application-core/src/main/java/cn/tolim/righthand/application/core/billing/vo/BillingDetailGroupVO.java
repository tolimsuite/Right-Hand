package cn.tolim.righthand.application.core.billing.vo;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;

@Data
public class BillingDetailGroupVO implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    private String creditUnit;

    private List<ModelBillingDetailVO> llm = new ArrayList<>();

    private List<ModelBillingDetailVO> image = new ArrayList<>();

    private List<ModelBillingDetailVO> video = new ArrayList<>();

    private List<ModelBillingDetailVO> voice = new ArrayList<>();
}
