/*
 * 文件说明：敏感内容检查服务：消息和文本入库前检测并抛出业务异常。
 * 主要公开能力：requireAllowed。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.recruit.common.BizException;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Lightweight, deterministic outbound chat filter. It is intentionally independent
 * of the AI model so sending a message never waits for model inference.
 */
@Service
public class SensitiveContentService {

    private static final Map<String, List<String>> WORDS = new LinkedHashMap<>();

    static {
        WORDS.put("ABUSE", List.of(
                "傻逼", "傻b", "傻x", "傻叉", "傻缺", "煞笔", "脑残", "智障", "贱人", "婊子", "你妈的", "操你妈", "操你",
                "草泥马", "cnm", "nmsl", "去死", "滚蛋", "王八蛋", "混蛋", "畜生", "狗东西", "神经病",
                "蠢货", "废物", "妈的", "他妈的", "垃圾东西", "人渣", "骗子死全家"
        ));
        WORDS.put("SEXUAL", List.of(
                "约炮", "裸聊", "一夜情", "包夜", "嫖娼", "卖淫", "招嫖", "援交", "黄色视频",
                "成人视频", "色情视频", "做爱", "性交易", "卖身", "开房", "陪睡", "特殊服务"
        ));
        WORDS.put("POLITICAL", List.of(
                "颠覆国家政权", "分裂国家", "煽动颠覆", "暴力恐怖", "恐怖主义", "法轮功", "台独", "藏独",
                "疆独", "港独", "东突", "六四事件", "支那", "反华", "辱华", "打倒共产党", "推翻政府",
                "颜色革命", "非法集会", "游行示威", "反政府"
        ));
        WORDS.put("ILLEGAL", List.of(
                "毒品", "贩毒", "制毒", "赌博", "开设赌场", "洗钱", "诈骗", "枪支", "弹药", "炸弹",
                "爆炸物", "砍人", "杀人", "自杀", "自残", "传销", "拉人头", "非法集资"
        ));
    }

    // 方法说明：requireAllowed：执行校验、解析或业务处理；最终结果和异常路径见方法实现。
    public void requireAllowed(String content) {
        if (content == null || content.isBlank()) {
            return;
        }
        String normalized = normalize(content);
        for (Map.Entry<String, List<String>> category : WORDS.entrySet()) {
            for (String word : category.getValue()) {
                if (normalized.contains(normalize(word))) {
                    throw new BizException(400, 40003,
                            "消息包含" + label(category.getKey()) + "，无法发送，请修改后再发送");
                }
            }
        }
    }

    private String normalize(String value) {
        return value.toLowerCase(Locale.ROOT)
                .replaceAll("[\\s\\p{Punct}，。！？、；：‘’“”（）【】《》·…—\\-]", "");
    }

    private String label(String category) {
        return switch (category) {
            case "ABUSE" -> "辱骂或人身攻击内容";
            case "SEXUAL" -> "色情低俗内容";
            case "POLITICAL" -> "政治敏感内容";
            case "ILLEGAL" -> "违法或危险内容";
            default -> "违规内容";
        };
    }
}
