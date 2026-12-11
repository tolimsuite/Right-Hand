package cn.tolim.righthand.ops.pricing;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.money.Money;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PricingRulesLoaderTest {

    private final PricingRulesLoader loader = new PricingRulesLoader();

    @Test
    void loadsRulesFromAFile(@TempDir Path directory) throws IOException {
        Path file = write(directory, """
                {"rules":[
                  {"capability":"IMAGE","metric":"IMAGE_GENERATION","resolutionTier":"2k","unitPrice":"0.40 USD"},
                  {"capability":"VIDEO","metric":"VIDEO_SECOND","videoMode":"PRO","unitPrice":"0.75 USD"},
                  {"capability":"LLM","metric":"LLM_1K_INPUT","unitPrice":"0.03 USD"},
                  {"capability":"LLM","metric":"LLM_1K_OUTPUT","unitPrice":"0.06 USD"}
                ]}
                """);

        PricingRules rules = loader.load(file);

        assertEquals(4, rules.rules().size());
        PriceRule image = rules.rules().get(0);
        assertEquals(PricingCapability.IMAGE, image.capability());
        assertEquals(PricingMetric.IMAGE_GENERATION, image.metric());
        assertEquals("2K", image.resolutionTier());
        assertEquals(Money.of("0.40", "USD"), image.unitPrice());
        assertEquals("pro", rules.rules().get(1).videoMode());
        assertNull(rules.rules().get(2).resolutionTier());
    }

    @Test
    void loadsThePackagedDefaultRules() {
        PricingEngine engine = new PricingEngine(loader.loadDefault());

        assertEquals(Money.of("0.04", "USD"), engine.quoteImage("1K", 1));
        assertEquals(Money.of("0.32", "USD"), engine.quoteImage("4K", 2));
        assertEquals(Money.of("0.04", "USD"), engine.quoteImage(null, 1));
        assertEquals(Money.of("0.60", "USD"), engine.quoteVideo("pro", 2));
        assertEquals(Money.of("0.20", "USD"), engine.quoteVideo("standard", 2));
        assertEquals(Money.of("0.04", "USD"), engine.quoteLlm(1000, 1000));
    }

    @Test
    void rejectsAMissingFile(@TempDir Path directory) {
        BizException exception = assertThrows(BizException.class, () -> loader.load(directory.resolve("absent.json")));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
    }

    @Test
    void rejectsMalformedJson(@TempDir Path directory) throws IOException {
        Path file = write(directory, "not-json");

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> loader.load(file)).errorCode());
    }

    @Test
    void rejectsAnEmptyRuleSet(@TempDir Path directory) throws IOException {
        Path file = write(directory, """
                {"rules":[]}
                """);

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> loader.load(file)).errorCode());
    }

    @Test
    void rejectsDuplicateRules(@TempDir Path directory) throws IOException {
        Path file = write(directory, """
                {"rules":[
                  {"capability":"IMAGE","metric":"IMAGE_GENERATION","unitPrice":"0.10 USD"},
                  {"capability":"IMAGE","metric":"IMAGE_GENERATION","unitPrice":"0.20 USD"}
                ]}
                """);

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> loader.load(file)).errorCode());
    }

    @Test
    void rejectsAMetricThatDoesNotMatchTheCapability(@TempDir Path directory) throws IOException {
        Path file = write(directory, """
                {"rules":[
                  {"capability":"IMAGE","metric":"VIDEO_SECOND","unitPrice":"0.10 USD"}
                ]}
                """);

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> loader.load(file)).errorCode());
    }

    @Test
    void rejectsASelectorOfTheWrongCapability(@TempDir Path directory) throws IOException {
        Path file = write(directory, """
                {"rules":[
                  {"capability":"IMAGE","metric":"IMAGE_GENERATION","videoMode":"pro","unitPrice":"0.10 USD"}
                ]}
                """);

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> loader.load(file)).errorCode());
    }

    @Test
    void rejectsANegativePrice(@TempDir Path directory) throws IOException {
        Path file = write(directory, """
                {"rules":[
                  {"capability":"IMAGE","metric":"IMAGE_GENERATION","unitPrice":"-0.10 USD"}
                ]}
                """);

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> loader.load(file)).errorCode());
    }

    @Test
    void rejectsAnUnknownCapability(@TempDir Path directory) throws IOException {
        Path file = write(directory, """
                {"rules":[
                  {"capability":"AUDIO","metric":"IMAGE_GENERATION","unitPrice":"0.10 USD"}
                ]}
                """);

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> loader.load(file)).errorCode());
    }

    @Test
    void rejectsAMixedCurrencyRuleSet(@TempDir Path directory) throws IOException {
        Path file = write(directory, """
                {"rules":[
                  {"capability":"IMAGE","metric":"IMAGE_GENERATION","unitPrice":"0.10 USD"},
                  {"capability":"VIDEO","metric":"VIDEO_SECOND","unitPrice":"0.20 CNY"}
                ]}
                """);

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> loader.load(file)).errorCode());
    }

    @Test
    void rejectsANullPath() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> loader.load(null)).errorCode());
    }

    @Test
    void rejectsANullMapper() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new PricingRulesLoader(null)).errorCode());
    }

    @Test
    void keepsTheDefaultRulesOnOneCurrency() {
        PricingRules rules = loader.loadDefault();

        List<String> currencies = rules.rules().stream()
                .map(rule -> rule.unitPrice().currency().getCurrencyCode())
                .distinct()
                .toList();
        assertEquals(List.of("USD"), currencies);
    }

    private static Path write(Path directory, String content) throws IOException {
        Path file = directory.resolve("pricing.json");
        Files.writeString(file, content);
        return file;
    }
}
