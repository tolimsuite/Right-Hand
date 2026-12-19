package cn.tolim.righthand.application.core.common.page;

import cn.tolim.righthand.communal.core.page.PageDomain;
import cn.tolim.righthand.communal.core.page.TableSupport;
import com.github.pagehelper.PageHelper;
import java.util.Objects;

public final class SafePageUtils {

    private SafePageUtils() {}

    private static final int DEFAULT_PAGE_NUM = 1;

    private static final int DEFAULT_PAGE_SIZE = 10;

    private static final int MAX_PAGE_SIZE = 100;

    public static void startClampedPage() {
        PageDomain pageDomain = TableSupport.buildPageRequest();
        startClampedPage(pageDomain.getPageNum(), pageDomain.getPageSize());
    }

    public static void startClampedPage(Integer rawPageNum, Integer rawPageSize) {
        int pageNum = (Objects.isNull(rawPageNum) || rawPageNum < 1) ? DEFAULT_PAGE_NUM : rawPageNum;
        int pageSize =
                Objects.isNull(rawPageSize) ? DEFAULT_PAGE_SIZE : Math.min(Math.max(rawPageSize, 1), MAX_PAGE_SIZE);
        PageHelper.startPage(pageNum, pageSize);
    }
}
