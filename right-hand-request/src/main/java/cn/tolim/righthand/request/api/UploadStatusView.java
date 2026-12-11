package cn.tolim.righthand.request.api;

public record UploadStatusView(String uploadId, String mediaType, long totalSize, long chunkSizeLimit,
                               int receivedChunks, int requiredChunks) {
}
