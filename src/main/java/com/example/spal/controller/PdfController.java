package com.example.spal.controller;

import com.example.spal.entity.result.Result;
import com.example.spal.utils.WriteFileToVoctore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.util.Objects;

@Slf4j
@RequiredArgsConstructor
@RestController
@RequestMapping("/ai/pdf")
public class PdfController {

    private final WriteFileToVoctore writeFileToVoctore;
    /**
     * 文件上传
     */
    @PostMapping("/upload")
    public Result uploadPdf(@RequestParam("file")
            MultipartFile file) {
        try {
            // 1. 校验文件格式
            String contentType = file.getContentType();
            // 定义一个变量，用于判断文件是否被允许
            boolean isAllowedType =
                    // PDF 文件
                    Objects.equals(contentType, "application/pdf") ||
                            // TXT 文件
                            Objects.equals(contentType, "text/plain") ||
                            // 常见图片格式
                            Objects.equals(contentType, "image/jpeg") ||
                            Objects.equals(contentType, "image/png") ||
                            Objects.equals(contentType, "application/msword") ||
                            // 新版 Word 文档
                            Objects.equals(contentType, "application/vnd.openxmlformats-officedocument.wordprocessingml.document");
            // 如果文件类型不在允许的列表中（即 isAllowedType 为 false），则返回错误
            if (!isAllowedType) {
                return Result.fail("只能上传 PDF, TXT, 图片或 Word 文档！");
            }
            // 3.写入向量库
            writeFileToVoctore.writeToVectorStore(file.getResource());
            return Result.ok();
        } catch (Exception e) {
            log.error("Failed to upload PDF. ", e);
            return Result.fail("上传文件失败！");
        }
    }
}
