package com.examledger.resources;

import com.examledger.identity.AccessPolicy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.io.IOException;
import java.net.URI;
import java.util.*;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/resources")
public class ResourceController {
  private final JdbcTemplate jdbc;
  private final AccessPolicy access;
  private final PrivateObjectStore storage;
  private final com.examledger.catalog.CatalogService catalog;

  public ResourceController(
      JdbcTemplate jdbc,
      AccessPolicy access,
      PrivateObjectStore storage,
      com.examledger.catalog.CatalogService catalog) {
    this.jdbc = jdbc;
    this.access = access;
    this.storage = storage;
    this.catalog = catalog;
  }

  public record Input(
      @NotNull UUID subjectId,
      UUID classroomId,
      @NotBlank @Size(max = 200) String title,
      @Size(max = 20000) String description,
      @NotBlank @Pattern(regexp = "PRIVATE|CLASSROOM|PUBLIC") String visibility,
      @NotBlank
          @Pattern(
              regexp =
                  "DOCUMENT|IMAGE|REVISION_NOTE|PRACTICE|PAST_PAPER|STUDY_GUIDE|LECTURE|LINK|ANNOUNCEMENT")
          String kind,
      @Size(max = 2000) String externalUrl,
      @Size(max = 160) String chapter,
      @Size(max = 160) String topic) {}

  @GetMapping
  public List<Map<String, Object>> list(
      Authentication auth,
      @RequestParam(defaultValue = "") String search,
      @RequestParam(required = false) UUID subjectId) {
    UUID user = user(auth);
    if (search.length() > 200) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    return jdbc.queryForList(
        "select"
            + " r.id,r.title,r.description,r.kind,r.visibility,r.external_url,r.original_filename,r.size_bytes,r.subject_id,(select"
            + " t.name from topics t where t.id=r.topic_id) as topic,(select c.name from topics t"
            + " join chapters c on c.id=t.chapter_id where t.id=r.topic_id) as chapter,s.name as"
            + " subject,u.full_name as teacher,exists(select 1 from resource_bookmarks b where"
            + " b.resource_id=r.id and b.user_id=?) as bookmarked,exists(select 1 from"
            + " resource_completions d where d.resource_id=r.id and d.student_id=?) as completed"
            + " from resources r join subjects s on s.id=r.subject_id join users u on"
            + " u.id=r.teacher_id where (r.visibility='PUBLIC' or r.teacher_id=? or"
            + " (r.visibility='CLASSROOM' and exists(select 1 from resource_classrooms rc join"
            + " enrollments e on e.classroom_id=rc.classroom_id where rc.resource_id=r.id and"
            + " e.student_id=? and e.status='APPROVED'))) and (cast(? as uuid) is null or"
            + " r.subject_id=?) and (r.title ilike ? or r.description ilike ?) order by"
            + " r.created_at desc limit 200",
        user,
        user,
        user,
        user,
        subjectId,
        subjectId,
        "%" + search + "%",
        "%" + search + "%");
  }

  @PostMapping
  @Transactional
  public Map<String, UUID> create(Authentication auth, @Valid @RequestBody Input input) {
    return Map.of("id", insert(auth, input, null, null, null));
  }

  @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @Transactional
  public Map<String, UUID> upload(
      Authentication auth,
      @Valid @RequestPart("metadata") Input input,
      @RequestPart("file") MultipartFile file)
      throws IOException {
    access.teacher(auth);
    if (input.externalUrl() != null && !input.externalUrl().isBlank())
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "A resource cannot contain both a file and a link");
    String key = storage.put(file);
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCompletion(int status) {
            if (status != STATUS_COMMITTED) storage.delete(key);
          }
        });
    return Map.of("id", insert(auth, input, key, file.getOriginalFilename(), file.getSize()));
  }

  private UUID insert(Authentication auth, Input input, String key, String filename, Long size) {
    UUID teacher = access.teacher(auth), id = UUID.randomUUID();
    if (input.classroomId() != null) access.ownClassroom(input.classroomId(), teacher);
    if (input.visibility().equals("CLASSROOM") && input.classroomId() == null)
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a classroom");
    if (input.externalUrl() != null && !input.externalUrl().isBlank()) {
      URI uri;
      try {
        uri = URI.create(input.externalUrl());
      } catch (IllegalArgumentException e) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid link");
      }
      if (!Set.of("https", "http").contains(Optional.ofNullable(uri.getScheme()).orElse(""))
          || uri.getHost() == null
          || uri.getUserInfo() != null)
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use a valid HTTP or HTTPS link");
    }
    jdbc.update(
        "insert into"
            + " resources(id,teacher_id,subject_id,title,description,kind,visibility,external_url,object_key,original_filename,size_bytes,topic_id)"
            + " values (?,?,?,?,?,?,?,?,?,?,?,?)",
        id,
        teacher,
        input.subjectId(),
        input.title(),
        input.description() == null ? "" : input.description(),
        input.kind(),
        input.visibility(),
        input.externalUrl() == null || input.externalUrl().isBlank() ? null : input.externalUrl(),
        key,
        filename,
        size,
        catalog.topic(input.subjectId(), input.chapter(), input.topic()));
    if (input.classroomId() != null)
      jdbc.update(
          "insert into resource_classrooms(resource_id,classroom_id,teacher_id) values (?,?,?)",
          id,
          input.classroomId(),
          teacher);
    jdbc.update(
        "insert into audit_logs(id,actor_id,action,entity_type,entity_id) values"
            + " (?,?,'RESOURCE_CREATED','resource',?)",
        UUID.randomUUID(),
        teacher,
        id);
    if (input.visibility().equals("CLASSROOM"))
      jdbc.update(
          "insert into notifications(id,user_id,title,body) select"
              + " gen_random_uuid(),student_id,'New learning resource',? from enrollments where"
              + " classroom_id=? and status='APPROVED'",
          input.title(),
          input.classroomId());
    return id;
  }

  @GetMapping("/{id}/file")
  public ResponseEntity<FileSystemResource> download(Authentication auth, @PathVariable UUID id) {
    Map<String, Object> row = readable(auth, id);
    if (row.get("object_key") == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    var resource = new FileSystemResource(storage.get((String) row.get("object_key")));
    if (!resource.exists()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    String filename =
        Optional.ofNullable((String) row.get("original_filename"))
            .orElse("download")
            .replaceAll("[\\r\\n]", "");
    return ResponseEntity.ok()
        .contentType(MediaType.APPLICATION_OCTET_STREAM)
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment()
                .filename(filename, java.nio.charset.StandardCharsets.UTF_8)
                .build()
                .toString())
        .header("X-Content-Type-Options", "nosniff")
        .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
        .body(resource);
  }

  @PostMapping("/{id}/bookmark")
  @Transactional
  public void bookmark(Authentication auth, @PathVariable UUID id) {
    UUID student = access.require(auth, "STUDENT");
    readable(auth, id);
    jdbc.update(
        "insert into resource_bookmarks(resource_id,user_id) values (?,?) on conflict do nothing",
        id,
        student);
  }

  @PostMapping("/{id}/complete")
  @Transactional
  public void complete(Authentication auth, @PathVariable UUID id) {
    UUID student = access.require(auth, "STUDENT");
    readable(auth, id);
    jdbc.update(
        "insert into resource_completions(resource_id,student_id) values (?,?) on conflict do"
            + " nothing",
        id,
        student);
  }

  private Map<String, Object> readable(Authentication auth, UUID id) {
    UUID user = user(auth);
    var rows =
        jdbc.queryForList(
            "select r.* from resources r where r.id=? and (r.visibility='PUBLIC' or r.teacher_id=?"
                + " or (r.visibility='CLASSROOM' and exists(select 1 from resource_classrooms rc"
                + " join enrollments e on e.classroom_id=rc.classroom_id where rc.resource_id=r.id"
                + " and e.student_id=? and e.status='APPROVED')))",
            id,
            user,
            user);
    if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    return rows.getFirst();
  }

  private UUID user(Authentication auth) {
    if (auth == null || !auth.isAuthenticated() || auth.getName().equals("anonymousUser"))
      return null;
    try {
      UUID id = UUID.fromString(auth.getName());
      return Boolean.TRUE.equals(
              jdbc.queryForObject(
                  "select exists(select 1 from users where id=? and status='ACTIVE' and"
                      + " email_verified_at is not null)",
                  Boolean.class,
                  id))
          ? id
          : null;
    } catch (IllegalArgumentException e) {
      return null;
    }
  }
}
