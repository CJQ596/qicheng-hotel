package com.hotel.system.service;

import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.util.List;

public interface FileStorageService {

    String upload(MultipartFile file, String module);

    List<String> uploadBatch(List<MultipartFile> files, String module);

    void delete(String fileUrl);

    File resolveFile(String objectKey);
}
