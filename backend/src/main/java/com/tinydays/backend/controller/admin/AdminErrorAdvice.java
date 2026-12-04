package com.tinydays.backend.controller.admin;

import com.tinydays.backend.storage.StorageException;

import org.springframework.http.HttpStatus;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@ControllerAdvice(basePackageClasses = AdminPageController.class)
public class AdminErrorAdvice {
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    @ResponseStatus(HttpStatus.CONTENT_TOO_LARGE)
    String oversized(Model model) {
        model.addAttribute("message", "업로드 용량을 초과했습니다. 8MB 이하 PNG 파일로 다시 시도해주세요.");
        return "error";
    }

    @ExceptionHandler(StorageException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    String storage(Model model) {
        model.addAttribute("message", "파일 저장소에 연결하지 못했습니다. 잠시 후 다시 시도해주세요.");
        return "error";
    }
}
