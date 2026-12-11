package com.buguagaoshu.tiktube.repository.impl;

import com.buguagaoshu.tiktube.enums.FileTypeEnum;
import com.buguagaoshu.tiktube.repository.FileStorageStrategy;
import com.buguagaoshu.tiktube.utils.FileUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;

/**
 * 本地磁盘存储策略（WebConfig.FILE_SAVE_LOCATION == 0）
 */
@Slf4j
@Component
public class LocalFileStorageStrategy implements FileStorageStrategy {

    private final Path root = Paths.get(FileTypeEnum.ROOT);

    @Override
    public boolean supports(int saveLocation) {
        return saveLocation == 0;
    }

    @Override
    public String store(MultipartFile file, String path, String filename) {
        File dest = new File(path);
        if (!dest.exists() && !dest.mkdirs()) {
            log.warn("创建目录失败: {}", path);
            return null;
        }
        try {
            Files.copy(file.getInputStream(), Paths.get(path, filename));
            return "/api/upload/" + path + "/" + filename;
        } catch (Exception e) {
            log.error("文件写入本地失败: {}/{}，原因: {}", path, filename, e.getMessage());
            return null;
        }
    }

    /**
     * 分片合并产物已经是一份完整的本地文件，直接换目录即可，不再走一遍 copy。
     * 临时目录（data/upload-tmp）与最终目录（file/yyyy/MM/dd）可能不在同一个分区，
     * ATOMIC_MOVE 跨分区会抛 AtomicMoveNotSupportedException，此时降级为 copy + delete。
     */
    @Override
    public String storeLocalFile(Path source, String path, String filename) {
        File dest = new File(path);
        if (!dest.exists() && !dest.mkdirs()) {
            log.warn("创建目录失败: {}", path);
            return null;
        }
        Path target = Paths.get(path, filename);
        try {
            try {
                Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return "/api/upload/" + path + "/" + filename;
        } catch (Exception e) {
            log.error("合并文件落盘失败: {}/{}，原因: {}", path, filename, e.getMessage());
            return null;
        }
    }

    @Override
    public boolean delete(String fileUrl, int saveLocation) {
        try {
            String pathStr = fileUrl.replace("/api/upload/" + FileTypeEnum.ROOT + "/", "");
            Path path = FileUtils.resolveSafely(root, pathStr);
            Files.delete(path);
            return true;
        } catch (Exception e) {
            log.warn("删除本地文件失败: {}, 原因: {}", fileUrl, e.getMessage());
            return false;
        }
    }
}
