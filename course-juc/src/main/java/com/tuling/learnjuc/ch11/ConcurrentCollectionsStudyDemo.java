package com.tuling.learnjuc.ch11;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * <p><strong>需求背景</strong> 商品页同时处理访问计数、访客去重和事件监听器。业务会一边遍历监听器，一边注册新的监听器。</p>
 * <p><strong>设计理由</strong> 单键计数用 ConcurrentHashMap.merge。访客去重用并发集合。监听器的改动少，用 CopyOnWriteArrayList 让一次遍历看到固定快照。</p>
 * <p><strong>直接写的后果</strong> get 后再 put 会让两个线程覆盖彼此的计数。普通 ArrayList 并发修改时既可能丢数据，也可能在迭代期间抛异常。</p>
 * <p><strong>适用场景</strong> 高并发键值访问用 ConcurrentHashMap。有排序或范围查询需要时用 ConcurrentSkipListMap。监听器少、读多写少时考虑写时复制，频繁写入会反复复制整个数组。</p>
 */
public class ConcurrentCollectionsStudyDemo {
    public static void main(String[] args) {
        ConcurrentMap<String, Integer> pageVisits = new ConcurrentHashMap<>();
        for (String page : Arrays.asList("home", "article", "home")) {
            // merge 对同一个键完成原子更新。分开写 get 和 put 会留下竞争窗口。
            pageVisits.merge(page, 1, Integer::sum);
        }

        Set<String> uniqueVisitors = ConcurrentHashMap.newKeySet();
        uniqueVisitors.add("u1");
        boolean addedAgain = uniqueVisitors.add("u1");

        List<String> listeners = new CopyOnWriteArrayList<>(Arrays.asList("email", "log"));
        Iterator<String> beforeChange = listeners.iterator();
        listeners.add("metrics");
        // 写入发布新数组，已创建的迭代器继续遍历创建时的旧数组。
        List<String> oldSnapshot = new ArrayList<>();
        beforeChange.forEachRemaining(oldSnapshot::add);

        if (pageVisits.get("home") != 2 || addedAgain || oldSnapshot.size() != 2 || listeners.size() != 3) {
            throw new IllegalStateException("容器结果不符合预期");
        }
        System.out.println("home 访问 " + pageVisits.get("home") + " 次，重复访客插入 " + addedAgain);
        System.out.println("旧迭代器 " + oldSnapshot + "，当前列表 " + listeners);
    }
}
