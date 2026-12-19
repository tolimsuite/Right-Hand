package cn.tolim.righthand.application.core.system.service.impl;

import cn.tolim.righthand.application.core.system.mapper.SysLogininforMapper;
import cn.tolim.righthand.core.domain.SysLogininfor;
import cn.tolim.righthand.core.service.ISysLogininforService;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class SysLogininforServiceImpl implements ISysLogininforService {

    @Autowired
    private SysLogininforMapper logininforMapper;

    @Override
    public void insertLogininfor(SysLogininfor logininfor) {
        logininforMapper.insertLogininfor(logininfor);
    }

    @Override
    public List<SysLogininfor> selectLogininforList(SysLogininfor logininfor) {
        return logininforMapper.selectLogininforList(logininfor);
    }

    @Override
    public List<SysLogininfor> selectLogininforByUserId(Long userId) {
        return logininforMapper.selectLogininforByUserId(userId);
    }

    @Override
    public int deleteLogininforByIds(Long[] infoIds) {
        return logininforMapper.deleteLogininforByIds(infoIds);
    }

    @Override
    public void cleanLogininfor() {
        logininforMapper.cleanLogininfor();
    }
}
