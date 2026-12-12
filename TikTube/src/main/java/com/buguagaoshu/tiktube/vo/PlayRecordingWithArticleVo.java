package com.buguagaoshu.tiktube.vo;

import com.buguagaoshu.tiktube.entity.ArticleEntity;
import com.buguagaoshu.tiktube.entity.PlayRecordingEntity;
import lombok.Data;

/**
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * create          2020-09-09 18:06
 */
@Data
public class PlayRecordingWithArticleVo {
    private PlayRecordingEntity playRecordingEntity;


    private ArticleEntity articleEntity;

    /**
     * 记录里最后观看的分 P 序号（1 基，与播放页 ?p= 一致）；分 P 已被删除时为 null
     */
    private Integer partNumber;

    /**
     * 该稿件的分 P 总数，单 P 稿件为 1
     */
    private Integer partCount;

    /**
     * 最后观看的分 P 时长（秒），历史记录进度条按它算，取不到时前端回退稿件总时长
     */
    private Double partDuration;
}
