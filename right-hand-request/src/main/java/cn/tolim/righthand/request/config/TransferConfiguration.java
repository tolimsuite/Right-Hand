package cn.tolim.righthand.request.config;

import cn.tolim.righthand.canvas.transfer.CanvasImportService;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.ObjectStorage;
import cn.tolim.righthand.domain.canvas.CanvasDocumentRepository;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.canvas.ShareRepository;
import cn.tolim.righthand.canvas.transfer.CanvasExportService;
import cn.tolim.righthand.canvas.transfer.CanvasShareService;
import cn.tolim.righthand.canvas.transfer.ChunkedUploadService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;

@Configuration(proxyBeanMethods = false)
public class TransferConfiguration {

    @Bean
    public CanvasShareService canvasShareService(CanvasRepository canvasRepository,
                                                 ShareRepository shareRepository,
                                                 CanvasDocumentRepository documentRepository) {
        return new CanvasShareService(canvasRepository, shareRepository, documentRepository, Clock.systemUTC());
    }

    @Bean
    public CanvasImportService canvasImportService(
            CanvasRepository canvasRepository,
            CanvasDocumentRepository documentRepository,
            AssetRepository assetRepository,
            ObjectStorage objectStorage,
            ObjectMapper objectMapper,
            @Value("${right-hand.import.max-entry-bytes:134217728}") long maxEntryBytes,
            @Value("${right-hand.import.max-total-bytes:268435456}") long maxTotalBytes) {
        return new CanvasImportService(canvasRepository, documentRepository, assetRepository, objectStorage,
                objectMapper, Clock.systemUTC(), maxEntryBytes, maxTotalBytes);
    }

    @Bean
    public CanvasExportService canvasExportService(CanvasRepository canvasRepository,
                                                   CanvasDocumentRepository documentRepository,
                                                   AssetRepository assetRepository,
                                                   ObjectStorage objectStorage,
                                                   ObjectMapper objectMapper) {
        return new CanvasExportService(canvasRepository, documentRepository, assetRepository, objectStorage,
                objectMapper, Clock.systemUTC());
    }

    @Bean
    public ChunkedUploadService chunkedUploadService(
            AssetRepository assetRepository,
            ObjectStorage objectStorage,
            ObjectMapper objectMapper,
            @Value("${right-hand.upload.temp-dir:./data/uploads}") String tempDirectory,
            @Value("${right-hand.upload.chunk-size:5242880}") long chunkSizeLimit,
            @Value("${right-hand.upload.session-ttl:1h}") Duration sessionTtl,
            @Value("${right-hand.upload.max-total-size:536870912}") long maxTotalSize) {
        return new ChunkedUploadService(assetRepository, objectStorage, objectMapper, Path.of(tempDirectory),
                chunkSizeLimit, sessionTtl, maxTotalSize, Clock.systemUTC());
    }
}
