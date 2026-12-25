package com.fitnote.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.fitnote.entity.BackupRecord;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.File;
import java.time.Duration;

/**
 * 备份 JSON 文件的解析结果缓存。
 *
 * <p>背景：管理端「备份预览 / 模板预览 / 用户画像部位分布」原本每次请求都要
 * {@code Files.readAllBytes()} 读整个备份文件 + 全量 Jackson 解析，文件越大越慢，
 * 是后台最明显的慢接口来源。</p>
 *
 * <p>策略：以 {@code backupId + 文件 mtime + 文件长度} 作为 key，
 * 文件一旦被替换/追加，key 自然变化 → 自动失效，无需手工维护一致性；
 * 文件被删除 → 每次调用都会先 stat 文件，直接判定不存在，不会命中旧缓存。</p>
 *
 * <p>容量：按「文件长度 × 4」估算内存占用做权重限制（JsonNode 树通常比原文大 3~10 倍），
 * 超过上限按 LRU 淘汰；默认上限 256MB，可通过配置调整或整体关闭。</p>
 */
@Slf4j
@Component
public class BackupJsonCache {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    /** 内存占用估算倍数（相对文件字节数） */
    private static final int WEIGHT_FACTOR = 4;

    private final Cache<String, Entry> cache;

    /** 派生结果缓存（如备份预览 VO、部位分布），key 与 JSON 缓存一致 */
    private final Cache<String, Object> derivedCache;

    @Value("${fitnote.cache.enabled:true}")
    private boolean enabled;

    public BackupJsonCache(@Value("${fitnote.cache.backup-max-weight-mb:256}") long maxWeightMb,
                           @Value("${fitnote.cache.ttl-seconds:600}") long ttlSeconds,
                           @Value("${fitnote.cache.derived-max-size:64}") long derivedMaxSize) {
        long maxWeight = Math.max(16L, maxWeightMb) * 1024L * 1024L;
        Duration ttl = Duration.ofSeconds(Math.max(10L, ttlSeconds));
        this.cache = Caffeine.newBuilder()
                .maximumWeight(maxWeight)
                .weigher((String k, Entry v) -> v.weight)
                .expireAfterWrite(ttl)
                .recordStats()
                .build();
        this.derivedCache = Caffeine.newBuilder()
                .maximumSize(Math.max(8L, derivedMaxSize))
                .expireAfterWrite(ttl)
                .build();
    }

    /**
     * 读取并解析备份文件（带缓存）。
     *
     * @param record 备份记录
     * @return 解析后的根节点；文件不存在或解析失败返回 null（由调用方决定如何处理）
     */
    public JsonNode load(BackupRecord record) {
        if (record == null || !StringUtils.hasText(record.getFilePath())) return null;
        File f = new File(record.getFilePath());
        if (!f.exists() || !f.isFile()) return null;

        String key = record.getId() + ":" + f.lastModified() + ":" + f.length();
        if (!enabled) {
            return parse(f);
        }
        Entry entry = cache.get(key, k -> {
            JsonNode node = parse(f);
            if (node == null) return null;   // 解析失败不缓存
            long len = f.length();
            long weight = len * WEIGHT_FACTOR;
            if (weight > Integer.MAX_VALUE) weight = Integer.MAX_VALUE;
            return new Entry(node, (int) weight);
        });
        return entry == null ? null : entry.node;
    }

    /** 手动清空全部缓存（例如执行了批量删除/清理之后） */
    public void invalidateAll() {
        cache.invalidateAll();
        derivedCache.invalidateAll();
    }

    /**
     * 备份文件的「版本签名」：id + mtime + length。文件不存在返回 null。
     * 可用于派生结果的缓存 key。
     */
    public String signature(BackupRecord record) {
        if (record == null || !StringUtils.hasText(record.getFilePath())) return null;
        File f = new File(record.getFilePath());
        if (!f.exists() || !f.isFile()) return null;
        return record.getId() + ":" + f.lastModified() + ":" + f.length();
    }

    /**
     * 读取派生结果缓存；未命中则用 supplier 计算并写入。
     * supplier 返回 null 时不缓存。
     *
     * <p>注意：{@code namespace} 必填且各调用方必须唯一。同一个备份文件会被解析成
     * 多种派生结果（备份预览 VO、部位分布 List 等），如果只按 signature 做 key，
     * 先写入的那一种会占住这个 key，另一种取到类型不匹配的对象只能返回 null，
     * 表现为「预览弹窗所有数据都是 0」。</p>
     */
    @SuppressWarnings("unchecked")
    public <T> T getDerived(String namespace, String signature, Class<T> type,
                            java.util.function.Supplier<T> supplier) {
        if (signature == null) return supplier.get();
        if (!enabled) return supplier.get();
        String key = namespace + "@" + signature;
        Object cached = derivedCache.get(key, k -> supplier.get());
        if (cached == null) return null;
        return type.isInstance(cached) ? (T) cached : null;
    }

    /** 缓存命中率等统计，便于验证优化效果 */
    public String stats() {
        return cache.stats().toString();
    }

    private JsonNode parse(File f) {
        try {
            return OBJECT_MAPPER.readTree(f);
        } catch (Exception e) {
            log.warn("parse backup file failed: {} ({})", f.getAbsolutePath(), e.getMessage());
            return null;
        }
    }

    private static final class Entry {
        final JsonNode node;
        final int weight;

        Entry(JsonNode node, int weight) {
            this.node = node;
            this.weight = weight;
        }
    }
}
