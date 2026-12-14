package com.bigdata.training.common;

public final class PageUtils {

    private PageUtils() {
    }

    public static long page(Long page) {
        return page == null || page < 1 ? 1 : page;
    }

    public static long size(Long size, int defaultSize, int maxSize) {
        if (size == null || size < 1) {
            return defaultSize;
        }
        return Math.min(size, maxSize);
    }
}
