package com.buguagaoshu.tiktube.dao;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.buguagaoshu.tiktube.entity.PollBallotEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 选票 DAO
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @date 2026-12-12
 */
@Mapper
public interface PollBallotDao extends BaseMapper<PollBallotEntity> {

    /** 单个投票的参与人数 */
    @Select("SELECT COUNT(*) FROM poll_ballot WHERE poll_id = #{pollId}")
    Long countVoters(@Param("pollId") Long pollId);

    /** 批量统计参与人数：pollId -> 人数（列名统一用小写别名，避免不同驱动大小写差异） */
    @Select("<script>" +
            "SELECT poll_id AS pollId, COUNT(*) AS cnt FROM poll_ballot WHERE poll_id IN " +
            "<foreach collection='pollIds' item='pid' open='(' separator=',' close=')'>#{pid}</foreach>" +
            " GROUP BY poll_id" +
            "</script>")
    List<Map<String, Object>> countVotersBatch(@Param("pollIds") Collection<Long> pollIds);

    /** 判断用户是否已经投过（唯一索引之外的友好提示） */
    @Select("SELECT COUNT(*) FROM poll_ballot WHERE poll_id = #{pollId} AND user_id = #{userId}")
    Long countByUser(@Param("pollId") Long pollId, @Param("userId") Long userId);
}
