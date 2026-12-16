package com.hmdp.utils;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import javax.annotation.Resource;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * @Description
 * @Author yying
 * @Date 2026-12-15
 */
@SpringBootTest
public class WorkerUtilsTest {
    @Resource
    private WorkerUtils workerUtils;
    private ExecutorService executorService = Executors.newFixedThreadPool(500);

    @Test
    public void nextIDTest() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(300);
        Runnable task = () -> {
            String prefix = "voucher:";
            for (int i = 0; i < 100; i++) {
                long nextID = workerUtils.nextID(prefix);
                System.out.println("nextID:" + nextID);
            }
            latch.countDown();
        };
        long begin = System.currentTimeMillis();
        for (int i = 0; i < 300; i++) {
            executorService.submit(task
            );
        }
        latch.await();
        long end = System.currentTimeMillis();
        System.out.println("time:" + (end - begin));
    }
}
