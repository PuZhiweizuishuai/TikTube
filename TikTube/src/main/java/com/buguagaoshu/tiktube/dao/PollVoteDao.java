package com.buguagaoshu.tiktube.dao;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.buguagaoshu.tiktube.entity.PollVoteEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 投票记录
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * @date 2026-12-11
 */
@Mapper
public interface PollVoteDao extends BaseMapper<PollVoteEntity> {

    /**
     * 按选项统计票数：option_id -> count
     */
    @Select("<script>" +
            "SELECT option_id AS optionId, COUNT(*) AS cnt FROM poll_vote " +
            "WHERE poll_id = #{pollId} GROUP BY option_id" +
            "</script>")
    List<Map<String, Object>> countByOption(@Param("pollId") Long pollId);

    /** 批量按投票+选项统计票数，评论列表一次性补齐，避免循环单查 */
    @Select("<script>" +
            "SELECT poll_id AS pollId, option_id AS optionId, COUNT(*) AS cnt FROM poll_vote " +
            "WHERE poll_id IN " +
            "<foreach collection='pollIds' item='pid' open='(' separator=',' close=')'>#{pid}</foreach>" +
            " GROUP BY poll_id, option_id" +
            "</script>")
    List<Map<String, Object>> countByOptionBatch(@Param("pollIds") Collection<Long> pollIds);

    /**
     * 批量查当前用户在一批投票里的选项票。多选时一个 poll 会返回多条。
     */
    @Select("<script>" +
            "SELECT * FROM poll_vote WHERE user_id = #{userId} AND poll_id IN " +
            "<foreach collection='pollIds' item='pid' open='(' separator=',' close=')'>#{pid}</foreach>" +
            "</script>")
    List<PollVoteEntity> selectUserVotes(@Param("pollIds") Collection<Long> pollIds,
                                         @Param("userId") Long userId);
}
