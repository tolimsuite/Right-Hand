package cn.tolim.righthand.communal.utils;

import cn.tolim.righthand.communal.core.page.PageDomain;
import cn.tolim.righthand.communal.core.page.TableSupport;
import cn.tolim.righthand.communal.utils.sql.SqlUtil;
import com.github.pagehelper.PageHelper;

public class PageUtils extends PageHelper {
    public static void startPage() {
        PageDomain pageDomain = TableSupport.buildPageRequest();
        Integer pageNum = pageDomain.getPageNum();
        Integer pageSize = pageDomain.getPageSize();
        String orderBy = SqlUtil.escapeOrderBySql(pageDomain.getOrderBy());
        Boolean reasonable = pageDomain.getReasonable();
        PageHelper.startPage(pageNum, pageSize, orderBy).setReasonable(reasonable);
    }

    public static void clearPage() {
        PageHelper.clearPage();
    }
}
