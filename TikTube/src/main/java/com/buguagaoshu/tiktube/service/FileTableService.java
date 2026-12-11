package com.buguagaoshu.tiktube.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.buguagaoshu.tiktube.utils.PageUtils;
import com.buguagaoshu.tiktube.entity.FileTableEntity;

import java.util.List;
import java.util.Map;

/**
 * 文件表
 *
 * @author Pu Zhiwei
 * @email puzhiweipuzhiwei@foxmail.com
 * @date 2020-09-05 14:38:43
 */
public interface FileTableService extends IService<FileTableEntity> {

    PageUtils queryPage(Map<String, Object> params);

    /**
     * 获取当前视频下的视频文件
     * @param id 视频ID
     * @return 视频包含的文件列表
     * */
    List<FileTableEntity> findArticleVideo(long id);

    List<FileTableEntity> findArticle(long id);


    FileTableEntity findFileByFilename(String fileName);


    /**
     * 更新文件状态
     * @param userId 文件所属用户
     * @param fileId 文件ID
     * @param fileType 文件类型
     * @param fileUrl 文件路径
     * @return 更新结果
     * */
    boolean updateFileStatus(long userId, long fileId, int fileType, String fileUrl);


    /**
     * @param endTime 结束时间
     * @param count 返回数量
     * 已弃用文件列表
     * */
    List<FileTableEntity> deprecatedFileList(long endTime, int count);


    /**
     * 更新文件信息
     * */
    boolean updateFileInfo(FileTableEntity fileTableEntity);

    /**
     * 秒传：按文件指纹 + 大小找一份可用的视频文件。
     * 只返回视频类型的记录，避免拿图片/附件的 hash 去命中。
     *
     * @param fileHash 文件 SHA-256
     * @param size     文件大小
     */
    FileTableEntity findVideoByHash(String fileHash, long size);
}

