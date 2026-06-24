package com.artisan.crust.controller.admin;

import com.artisan.crust.dto.PresignRequest;
import com.artisan.crust.dto.PresignResponse;
import com.artisan.crust.service.StorageService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/uploads")
public class UploadController {

    private final StorageService storageService;

    public UploadController(StorageService storageService) {
        this.storageService = storageService;
    }

    @PostMapping("/presign")
    public PresignResponse presign(@Valid @RequestBody PresignRequest request) {
        return storageService.presignUpload(request);
    }
}
