package com.examledger.resources;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/** Private local object storage. Keys are server-generated UUIDs, never user paths. */
@Service
public class PrivateObjectStore {
  private final Path root;

  public PrivateObjectStore(@Value("${examledger.storage-root:./data/objects}") String root) {
    this.root = Path.of(root).toAbsolutePath().normalize();
  }

  public String put(MultipartFile file) throws IOException {
    if (file.isEmpty() || file.getSize() > 20 * 1024 * 1024)
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "File must contain 1 byte to 20 MB");
    String name =
        Optional.ofNullable(file.getOriginalFilename()).orElse("").toLowerCase(Locale.ROOT);
    String extension = name.contains(".") ? name.substring(name.lastIndexOf('.') + 1) : "";
    if (!Set.of("pdf", "docx", "pptx", "xlsx", "png", "jpg", "jpeg").contains(extension))
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Supported files: PDF, DOCX, PPTX, XLSX, PNG and JPEG");
    byte[] header;
    try (InputStream input = file.getInputStream()) {
      header = input.readNBytes(8);
    }
    boolean valid =
        switch (extension) {
          case "pdf" ->
              header.length >= 5
                  && new String(header, 0, 5, java.nio.charset.StandardCharsets.US_ASCII)
                      .equals("%PDF-");
          case "png" -> Arrays.equals(header, new byte[] {(byte) 137, 80, 78, 71, 13, 10, 26, 10});
          case "jpg", "jpeg" ->
              header.length >= 3
                  && header[0] == (byte) 255
                  && header[1] == (byte) 216
                  && header[2] == (byte) 255;
          default ->
              header.length >= 4
                  && header[0] == 80
                  && header[1] == 75
                  && header[2] == 3
                  && header[3] == 4;
        };
    if (!valid)
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "File signature does not match its extension");
    Files.createDirectories(root);
    String key = UUID.randomUUID() + "." + extension;
    try (InputStream input = file.getInputStream()) {
      Files.copy(input, root.resolve(key));
    }
    return key;
  }

  public Path get(String key) {
    if (!key.matches("[0-9a-f-]{36}\\.(pdf|docx|pptx|xlsx|png|jpg|jpeg)"))
      throw new IllegalArgumentException("Invalid object key");
    return root.resolve(key);
  }

  public void delete(String key) {
    try {
      Files.deleteIfExists(get(key));
    } catch (IOException e) {
      throw new IllegalStateException("Object cleanup failed", e);
    }
  }
}
