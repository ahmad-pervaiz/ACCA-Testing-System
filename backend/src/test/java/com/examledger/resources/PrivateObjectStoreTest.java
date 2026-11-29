package com.examledger.resources;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

class PrivateObjectStoreTest {
  @TempDir Path directory;

  @Test
  void generatesSafeObjectKeysAndPreservesBytes() throws Exception {
    var store = new PrivateObjectStore(directory.toString());
    byte[] bytes = "%PDF-1.7\nfixture".getBytes();
    String key =
        store.put(new MockMultipartFile("file", "../../notes.pdf", "application/pdf", bytes));
    assertFalse(key.contains(".."));
    assertArrayEquals(bytes, Files.readAllBytes(store.get(key)));
    store.delete(key);
    assertFalse(Files.exists(store.get(key)));
  }

  @Test
  void rejectsWrongSignaturesAndExecutableFiles() {
    var store = new PrivateObjectStore(directory.toString());
    assertThrows(
        ResponseStatusException.class,
        () ->
            store.put(
                new MockMultipartFile(
                    "file", "notes.pdf", "application/pdf", "<script>".getBytes())));
    assertThrows(
        ResponseStatusException.class,
        () ->
            store.put(
                new MockMultipartFile("file", "script.html", "text/html", "<script>".getBytes())));
    assertThrows(IllegalArgumentException.class, () -> store.get("../../passwords"));
  }
}
