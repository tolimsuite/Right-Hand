package cn.tolim.righthand.application.core.system.service;

public interface ILogArchiveService {

    int archiveOperLog(int keepDays);

    int archiveLogininfor(int keepDays);
}
