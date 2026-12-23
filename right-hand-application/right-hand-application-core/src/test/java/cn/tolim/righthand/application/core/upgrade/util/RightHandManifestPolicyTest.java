package cn.tolim.righthand.application.core.upgrade.util;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.tolim.righthand.application.core.upgrade.dto.UpgradeManifest;
import org.junit.jupiter.api.Test;

class RightHandManifestPolicyTest {

    @Test
    void acceptsRightHandProductSpellings() {
        assertTrue(RightHandManifestPolicy.isRightHandProduct("RightHand"));
        assertTrue(RightHandManifestPolicy.isRightHandProduct("right-hand"));
        assertTrue(RightHandManifestPolicy.isRightHandProduct("right_hand"));
        assertTrue(RightHandManifestPolicy.isRightHandProduct("righthand"));
        assertTrue(RightHandManifestPolicy.isRightHandProduct(" right hand "));

        UpgradeManifest manifest = new UpgradeManifest();
        manifest.setProduct("RightHand");
        assertTrue(RightHandManifestPolicy.isRightHandManifest(manifest));
    }

    @Test
    void rejectsMissingOrUpstreamProductIdentity() {
        assertFalse(RightHandManifestPolicy.isRightHandProduct(null));
        assertFalse(RightHandManifestPolicy.isRightHandProduct(""));
        assertFalse(RightHandManifestPolicy.isRightHandProduct("AID"));
        assertFalse(RightHandManifestPolicy.isRightHandProduct("AID Studio"));
        assertFalse(RightHandManifestPolicy.isRightHandProduct("RightHand Studio"));
        assertFalse(RightHandManifestPolicy.isRightHandManifest(null));

        UpgradeManifest manifest = new UpgradeManifest();
        manifest.setProduct("AID");
        manifest.setProductVersion("9.9.9");
        assertFalse(RightHandManifestPolicy.isRightHandManifest(manifest));
    }

    @Test
    void detectsLegacyAidStudioManifestUrls() {
        assertTrue(
                RightHandManifestPolicy.isLegacyAidStudioUrl("https://cdn.aidstudio.com.cn/aid/release/latest.json"));
        assertTrue(RightHandManifestPolicy.isLegacyAidStudioUrl(
                "https://gitee.com/gzxx-2025/aid-studio/raw/master/release/latest.json"));
        assertTrue(RightHandManifestPolicy.isLegacyAidStudioUrl(
                "https://gitee.com/gzxx-2025/aid-server/raw/master/release/latest.json"));
        assertTrue(RightHandManifestPolicy.isLegacyAidStudioUrl(
                "https://raw.githubusercontent.com/gzxx-2025/aid-studio/master/release/latest.json"));
        assertTrue(RightHandManifestPolicy.isLegacyAidStudioUrl(
                "https://github.com/shijue-aid/aid-studio/releases/latest"));
        assertTrue(RightHandManifestPolicy.isLegacyAidStudioUrl(
                "https://api.atomgit.com/api/v5/repos/shijue-aid/aid-studio/raw/release%2Flatest.json"));
        assertTrue(RightHandManifestPolicy.isLegacyAidStudioUrl("/aid/release/latest.json"));
    }

    @Test
    void allowsNonUpstreamRightHandManifestUrls() {
        assertFalse(RightHandManifestPolicy.isLegacyAidStudioUrl(null));
        assertFalse(RightHandManifestPolicy.isLegacyAidStudioUrl(""));
        assertFalse(RightHandManifestPolicy.isLegacyAidStudioUrl("not a url"));
        assertFalse(RightHandManifestPolicy.isLegacyAidStudioUrl("https://releases.right-hand.example/latest.json"));
        assertFalse(RightHandManifestPolicy.isLegacyAidStudioUrl("https://download.right-hand.cn/release/latest.json"));
    }
}
