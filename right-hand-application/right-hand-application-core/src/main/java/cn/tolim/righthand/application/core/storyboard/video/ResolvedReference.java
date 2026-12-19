package cn.tolim.righthand.application.core.storyboard.video;

public class ResolvedReference {
    private final int originalN;

    private final String formName;

    private final String assetName;

    private final String assetType;

    private final boolean settingCard;

    private final String url;

    public ResolvedReference(
            int originalN, String formName, String assetName, String assetType, boolean settingCard, String url) {
        this.originalN = originalN;
        this.formName = formName;
        this.assetName = assetName;
        this.assetType = assetType;
        this.settingCard = settingCard;
        this.url = url;
    }

    public int getOriginalN() {
        return originalN;
    }

    public String getFormName() {
        return formName;
    }

    public String getAssetName() {
        return assetName;
    }

    public String getAssetType() {
        return assetType;
    }

    public boolean isSettingCard() {
        return settingCard;
    }

    public String getUrl() {
        return url;
    }

    public String displayName() {
        if (assetName != null && !assetName.isBlank()) {
            return assetName;
        }
        return formName == null ? "" : formName;
    }

    public String typeLabel() {
        if (assetType == null) {
            return "参考";
        }
        switch (assetType) {
            case "character":
                return settingCard ? "角色设定卡" : "角色";
            case "scene":
                return "场景";
            case "prop":
                return "道具";
            default:
                return "参考";
        }
    }

    public boolean isCharacter() {
        return "character".equals(assetType);
    }
}
