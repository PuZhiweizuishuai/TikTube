package com.buguagaoshu.tiktube.repository;


import com.buguagaoshu.tiktube.entity.FileTableEntity;
import com.buguagaoshu.tiktube.vo.VditorFiles;
import org.springframework.web.multipart.MultipartFile;

import java.io.FileNotFoundException;
import java.nio.file.Path;
import java.util.List;


/**
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * create          2020-07-02 17:49
 */
public interface FileRepository {
    /**
     * 使用 Vditor 编辑器上传时返回的数据
     * */
    VditorFiles vditorFileSave(MultipartFile[] files, Long userId);

    /**
     * 图片或视频上传接口
     * */
    List<FileTableEntity> videoAndPhotoSave(MultipartFile[] files, Integer type, Long userId) throws FileNotFoundException;

    /**
     * 分片上传合并产物入库：解析视频信息 → 落存储 → 写文件表。
     *
     * <p>与 {@link #videoAndPhotoSave} 的区别是数据源已经是一份完整的本地文件，
     * 因此用 {@code FFmpegUtils.getVideoInfo(File)} 解析（可 seek），
     * 落存储走 {@code storeLocalFile}（本地直接 move，不再复制一遍）。
     *
     * @param mergedFile 合并完成的本地文件
     * @param suffix     已通过白名单校验的后缀（大写，含点）
     * @param originalName 上传时的原始文件名
     * @param userId     上传人
     * @param fileHash   文件 SHA-256（可为 null）
     * @return 成功返回已落库的文件实体，失败返回 null（源文件会被保留，便于重试）
     */
    FileTableEntity videoFileSaveFromLocal(Path mergedFile, String suffix, String originalName,
                                           Long userId, String fileHash);


    /**
     * 加载文件
     * */
    Path load(String filePath) throws FileNotFoundException;

    /**
     * 删除本地文件和数据库文件
     *
     */
    boolean deleteFileWithDatabase(FileTableEntity fileTableEntity);

    /**
     * 删除本地文件
     * */
    boolean deleteFile(FileTableEntity fileTableEntity);
}
