package com.hmdp.utils;

/**
 * @Description
 * @Author yying
 * @Date 2026-12-17
 */
public interface ILockUtils {

    boolean retrieveLock(long time);

    void releaseLock();
}
