package com.bigdata.training.task;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.bigdata.training.common.BusinessException;
import com.bigdata.training.common.SecurityUtils;
import com.bigdata.training.entity.BigdataTaskFile;
import com.bigdata.training.mapper.BigdataTaskFileMapper;
import com.bigdata.training.security.LoginUser;
import com.bigdata.training.vo.TaskFileVO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 实训任务资料：任务书、环境说明等老师上传，学生下载到本地。
 */
@Service
public class TaskFileService {

    private static final long MAX_FILE_SIZE = 50L * 1024 * 1024;
    private static final Set<String> ALLOWED_EXTENSIONS = new HashSet<String>(Arrays.asList(
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "zip", "rar", "7z",
            "png", "jpg", "jpeg", "gif", "csv"
    ));

    private final BigdataTaskFileMapper fileMapper;
    private final TaskService taskService;

    @Value("${app.upload-dir:./uploads}")
    private String uploadDir;

    public TaskFileService(BigdataTaskFileMapper fileMapper, TaskService taskService) {
        this.fileMapper = fileMapper;
        this.taskService = taskService;
    }

    public List<TaskFileVO> list(Long taskId) {
        taskService.requireView(taskId, SecurityUtils.currentUser());
        List<BigdataTaskFile> files = fileMapper.selectList(new LambdaQueryWrapper<BigdataTaskFile>()
                .eq(BigdataTaskFile::getTaskId, taskId)
                .orderByDesc(BigdataTaskFile::getCreateTime));
        List<TaskFileVO> result = new ArrayList<TaskFileVO>();
        for (BigdataTaskFile file : files) {
            result.add(toVO(file));
        }
        return result;
    }

    public TaskFileVO upload(Long taskId, MultipartFile file) {
        LoginUser user = SecurityUtils.currentUser();
        taskService.requireManage(taskId, user);
        if (file == null || file.isEmpty()) {
            throw new BusinessException("请选择要上传的文件");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new BusinessException("单个文件不能超过 50 MB");
        }
        String originalName = safeOriginalName(file.getOriginalFilename());
        String extension = extensionOf(originalName);
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new BusinessException("不支持的文件类型，仅支持 PDF/Office/压缩包/图片/文本");
        }
        String storedName = UUID.randomUUID().toString().replace("-", "") + "." + extension;
        Path root = uploadRoot();
        try {
            Files.createDirectories(root);
            Path target = root.resolve(storedName).normalize();
            if (!target.startsWith(root)) {
                throw new BusinessException("非法的文件路径");
            }
            try (InputStream input = file.getInputStream()) {
                Files.copy(input, target, StandardCopyOption.REPLACE_EXISTING);
            }
            BigdataTaskFile record = new BigdataTaskFile();
            record.setTaskId(taskId);
            record.setOriginalName(originalName);
            record.setStoredName(storedName);
            record.setContentType(StringUtils.hasText(file.getContentType())
                    ? file.getContentType() : MediaType.APPLICATION_OCTET_STREAM_VALUE);
            record.setFileSize(file.getSize());
            record.setUploaderId(user.getUserId());
            record.setUploaderName(StringUtils.hasText(user.getRealName()) ? user.getRealName() : user.getUsername());
            record.setCreateTime(LocalDateTime.now());
            fileMapper.insert(record);
            return toVO(record);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException("保存任务资料失败: " + e.getMessage());
        }
    }

    public ResponseEntity<Resource> download(Long taskId, Long fileId) {
        taskService.requireView(taskId, SecurityUtils.currentUser());
        BigdataTaskFile record = requireFile(taskId, fileId);
        Path root = uploadRoot();
        Path target = root.resolve(record.getStoredName()).normalize();
        if (!target.startsWith(root) || !Files.isRegularFile(target)) {
            throw BusinessException.notFound("任务资料文件不存在");
        }
        Resource resource = new FileSystemResource(target);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(record.getOriginalName(), StandardCharsets.UTF_8)
                .build();
        MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;
        try {
            mediaType = MediaType.parseMediaType(record.getContentType());
        } catch (Exception ignored) {
            // 使用二进制流
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(mediaType)
                .contentLength(record.getFileSize() == null ? 0 : record.getFileSize())
                .body(resource);
    }

    public void delete(Long taskId, Long fileId) {
        taskService.requireManage(taskId, SecurityUtils.currentUser());
        BigdataTaskFile record = requireFile(taskId, fileId);
        fileMapper.deleteById(record.getId());
        try {
            Path target = uploadRoot().resolve(record.getStoredName()).normalize();
            if (target.startsWith(uploadRoot())) {
                Files.deleteIfExists(target);
            }
        } catch (Exception ignored) {
            // 数据库记录已删除，磁盘文件清理失败不影响主流程
        }
    }

    private BigdataTaskFile requireFile(Long taskId, Long fileId) {
        BigdataTaskFile record = fileMapper.selectById(fileId);
        if (record == null || !taskId.equals(record.getTaskId())) {
            throw BusinessException.notFound("任务资料不存在");
        }
        return record;
    }

    private Path uploadRoot() {
        return Paths.get(uploadDir == null ? "./uploads" : uploadDir).toAbsolutePath().normalize();
    }

    private String safeOriginalName(String name) {
        if (!StringUtils.hasText(name)) {
            return "task-file";
        }
        String cleaned = name.replace("\\", "/");
        cleaned = cleaned.substring(cleaned.lastIndexOf('/') + 1);
        cleaned = cleaned.replaceAll("[\\r\\n\\t]", "_").trim();
        if (cleaned.isEmpty() || cleaned.length() > 200) {
            return "task-file";
        }
        return cleaned;
    }

    private String extensionOf(String name) {
        int index = name.lastIndexOf('.');
        if (index < 0 || index == name.length() - 1) {
            return "";
        }
        return name.substring(index + 1).toLowerCase();
    }

    private TaskFileVO toVO(BigdataTaskFile file) {
        TaskFileVO vo = new TaskFileVO();
        vo.setId(file.getId());
        vo.setTaskId(file.getTaskId());
        vo.setOriginalName(file.getOriginalName());
        vo.setContentType(file.getContentType());
        vo.setFileSize(file.getFileSize());
        vo.setFileSizeText(sizeText(file.getFileSize()));
        vo.setUploaderName(file.getUploaderName());
        vo.setCreateTime(file.getCreateTime());
        return vo;
    }

    private String sizeText(Long size) {
        if (size == null || size <= 0) {
            return "0 B";
        }
        if (size < 1024) {
            return size + " B";
        }
        if (size < 1024 * 1024) {
            return String.format("%.1f KB", size / 1024.0);
        }
        return String.format("%.1f MB", size / (1024.0 * 1024.0));
    }
}
