package cn.tolim.righthand.application.core.modelhealth.service;

public interface ModelHealthArchiveService {

    int archiveAndCleanup(int keepDays);
}
